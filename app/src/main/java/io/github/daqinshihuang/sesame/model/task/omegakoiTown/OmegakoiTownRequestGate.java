package io.github.daqinshihuang.sesame.model.task.omegakoiTown;

import org.json.JSONObject;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionPacer;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberLoopGuard;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberRequestGate;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 小镇（omegakoiTown）统一请求闸门。
 *
 * <p>此前小镇 20 个 RPC 全部直连 {@code ApplicationHook.requestString}（任务列表/领奖、签到、
 * 房屋产品/收金、建造/买地、场景任务、气球、用户信息、人群匹配、配置查询），既无每日预算也无
 * 单轮节拍：每 6 小时一轮会把整包请求重新打一遍，收金/任务逐条触发时更会在同一轮连续发出，
 * 命中风控（1009）或服务端上限后仍按轮次继续。
 *
 * <p>本闸门把整包小镇 RPC（{@link OmegakoiTownRpcCall} 20 个接口）纳入：
 * <ul>
 *   <li>每日预算：按接口路径（+ 房屋/任务/地块等关键参数）映射到 {@code MemberActionBudget} 的
 *       小镇分类（{@code town.*}），落盘 {@code town_daily_budget.json}；</li>
 *   <li>节拍：最小间隔 500ms + 250ms 稳定抖动；</li>
 *   <li>循环守卫：单轮 300 次请求上限、同 key 尝试上限（收金/首页最宽、任务次之、建造/场景/
 *       用户中等、签到/人群/配置收紧）；</li>
 *   <li>熔断：连续 3 次失败、风控（1009/操作频繁）、繁忙（102）、终态（参数非法/活动结束/未开通）、
 *       不支持 RPC（400000040）立即停本轮；</li>
 *   <li>结果分级：复用共享 {@link MemberResultPolicy}；单房屋/单任务「已达上限 / 已领取 / 已完成」
 *       按已完成收尾、不熔断整轮——同一轮还有其它房屋和任务要继续；{@code serverGuardReplay}
 *       本地冷却回放豁免为 {@code ALREADY_DONE}。</li>
 * </ul>
 *
 * <p>用法：每轮入口（{@link OmegakoiTown#run()}）调 {@link #beginRound()}；RPC 前
 * {@link #allow(String, String)}；RPC 后 {@link #record(String)}；循环里用 {@link #isStopped()} 提前退出。
 */
public final class OmegakoiTownRequestGate {

    /** 单轮最多请求次数（覆盖任务逐条领奖、房屋逐栋收金、场景任务与其它查询）。 */
    private static final int MAX_ROUND_REQUESTS = 300;
    /** 最小请求间隔（毫秒）。 */
    private static final long MIN_INTERVAL_MS = 500L;
    /** 抖动幅度（毫秒）：稳定伪随机，避免机械固定节奏。 */
    private static final long JITTER_MS = 250L;
    /** 连续失败熔断阈值。 */
    private static final int MAX_CONSECUTIVE_FAILURES = 3;
    /** 同 key 单轮最多尝试次数（默认值；分类放宽/收紧见 {@link #maxAttemptsFor(String)}）。 */
    private static final int DEFAULT_MAX_ATTEMPTS_PER_KEY = 6;

    /** 全局闸门：单进程单实例，跨轮由 {@link #beginRound()} 重置。 */
    private static final MemberRequestGate GATE = new MemberRequestGate(
            "omegakoiTown",
            new MemberActionPacer(MAX_ROUND_REQUESTS, MIN_INTERVAL_MS, JITTER_MS, MAX_CONSECUTIVE_FAILURES),
            new MemberLoopGuard(MAX_ROUND_REQUESTS, 16, DEFAULT_MAX_ATTEMPTS_PER_KEY,
                    MAX_CONSECUTIVE_FAILURES, 3),
            OmegakoiTownBudget::consume);

    private OmegakoiTownRequestGate() {
    }

    /** 每轮开头调用：重置节拍与守卫，并校验业务日预算。 */
    public static void beginRound() {
        GATE.beginRound();
        OmegakoiTownBudget.roll();
    }

    /** 当前是否已熔断（风控 / 繁忙 / 终态 / 不支持 / 连续失败 / 单轮预算耗尽）。 */
    public static boolean isStopped() {
        return GATE.isStopped();
    }

    /**
     * 请求前门控：未熔断 + 同 key 本轮尝试未超上限 + 对应分类每日预算未超限。
     *
     * @param key      RPC 路径 + 关键参数（houseId / taskId / groundId / questId 等）
     * @param category {@code MemberActionBudget.CAT_TOWN_*} 分类
     */
    public static boolean allow(String key, String category) {
        return !GATE.isStopped()
                && GATE.tryRequest(key, maxAttemptsFor(category))
                && GATE.consumeBudget(category);
    }

    /**
     * 同 key 单轮尝试上限：收金与首页查询（逐房屋 collect/查询）最宽；任务逐条领奖次之；
     * 建造/场景任务/用户信息中等；签到、人群匹配与配置查询收紧。
     */
    static int maxAttemptsFor(String category) {
        if (MemberActionBudget.CAT_TOWN_COLLECT.equals(category)) {
            return 30;
        }
        if (MemberActionBudget.CAT_TOWN_HOME.equals(category)) {
            return 30;
        }
        if (MemberActionBudget.CAT_TOWN_TASK.equals(category)) {
            return 20;
        }
        if (MemberActionBudget.CAT_TOWN_BUILD.equals(category)) {
            return 12;
        }
        if (MemberActionBudget.CAT_TOWN_QUEST.equals(category)) {
            return 12;
        }
        if (MemberActionBudget.CAT_TOWN_USER.equals(category)) {
            return 12;
        }
        return DEFAULT_MAX_ATTEMPTS_PER_KEY;
    }

    /** 登记一次响应文本：解析后分级；空响应按可重试。 */
    public static void record(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            GATE.record(MemberResultPolicy.Outcome.RETRYABLE);
            return;
        }
        try {
            GATE.record(classify(new JSONObject(raw)));
        } catch (Throwable t) {
            GATE.record(MemberResultPolicy.Outcome.UNKNOWN);
        }
    }

    /** 直接登记一次已解析响应（供已持有 JSONObject 的调用点复用）。 */
    public static void record(JSONObject jo) {
        GATE.record(classify(jo));
    }

    /** 直接按共享结果分级登记。 */
    public static void record(MemberResultPolicy.Outcome outcome) {
        GATE.record(outcome);
    }

    /** 登记一次请求异常（网络 / 超时 / 解析失败等）：按可重试登记，连续异常同样熔断。 */
    public static void recordFailure() {
        GATE.record(MemberResultPolicy.Outcome.RETRYABLE);
    }

    /**
     * 小镇响应分级：复用共享 {@link MemberResultPolicy#classify(JSONObject)}。
     *
     * <p>单房屋/单任务上限（已达上限/已领取/今日已满）与次数上限只停当前项，按已完成收尾，
     * 不熔断整轮——同一轮还要继续其它房屋与任务；ServerGuard 本地冷却回放豁免为已完成。
     */
    static MemberResultPolicy.Outcome classify(JSONObject jo) {
        if (jo == null) {
            return MemberResultPolicy.Outcome.UNKNOWN;
        }
        // ServerGuard 本地冷却回放：没有真正打到服务端，不得当成一次新的失败去累计熔断
        if (jo.optBoolean("serverGuardReplay", false)) {
            return MemberResultPolicy.Outcome.ALREADY_DONE;
        }
        MemberResultPolicy.Outcome shared = MemberResultPolicy.classify(jo);
        // 小镇的配额是逐房屋/逐任务的：命中上限只停该项，不熔断整轮
        if (shared == MemberResultPolicy.Outcome.QUOTA_LIMIT) {
            return MemberResultPolicy.Outcome.ALREADY_DONE;
        }
        return shared;
    }

    /** 文本形态分级（便于单测）。 */
    static MemberResultPolicy.Outcome classify(String raw) {
        if (raw == null) {
            return MemberResultPolicy.Outcome.UNKNOWN;
        }
        if (raw.trim().isEmpty()) {
            return MemberResultPolicy.Outcome.RETRYABLE;
        }
        try {
            return classify(new JSONObject(raw));
        } catch (Throwable t) {
            return MemberResultPolicy.Outcome.UNKNOWN;
        }
    }

    /** 等待到下一次可请求（统一节拍）；已熔断时不等待。 */
    public static void sleep() {
        GATE.sleep();
    }

    /**
     * 兼容原先可能出现的业务等待：先走统一节拍，再补足原有更大间隔；已熔断时立即返回，
     * 避免熔断后仍空等长时间。
     */
    public static void pause(long interval) {
        if (GATE.isStopped()) {
            return;
        }
        long start = System.currentTimeMillis();
        GATE.sleep();
        long min = Math.max(interval, MIN_INTERVAL_MS);
        long spent = System.currentTimeMillis() - start;
        if (spent < min) {
            TimeUtil.sleep(min - spent);
        }
    }

    /** 熔断原因（日志用）：节拍器原因 / 循环守卫原因。 */
    public static String stopDetail() {
        return GATE.pacerStopReason() + "/" + GATE.guardStopReason();
    }
}
