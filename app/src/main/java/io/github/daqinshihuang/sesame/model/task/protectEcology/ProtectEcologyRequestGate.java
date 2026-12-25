package io.github.daqinshihuang.sesame.model.task.protectEcology;

import org.json.JSONObject;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionPacer;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberLoopGuard;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberRequestGate;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 保护生态（protectEcology）统一请求闸门。
 *
 * <p>此前保护生态只有条目级 {@link ProtectLoopGuard}（80 次轮内预算、单项目尝试上限、两条保护地
 * 入口去重）与保护地每日次数 {@link ProtectDailyQuota}，但网络层没有任何统一门控：合种列表/详情/
 * 浇水/排行、森林与保护地逐项目 query+exchange（护林员单项目最高 30 次）、碳中和与能量 PK 古树
 * 逐级助力和浇水、海洋逐海滩查询与兑换，全部直连 {@code ApplicationHook.requestString}；8 处固定
 * {@code TimeUtil.sleep(300/500)} 自己控节奏。一旦命中风控（1009）或服务端上限，列表与详情查询仍会
 * 一轮轮继续打。
 *
 * <p>本闸门把整包保护生态 RPC（{@link ProtectEcologyRpcCall} 统一入口，{@link ProtectTreeRpcCall}、
 * {@link CooperateRpcCall}、{@link ProtectOceanRpcCall} 全部方法共 15 个接口）纳入：
 * <ul>
 *   <li>每日预算：按接口路径（+ 活动 actionCode）映射到 {@code MemberActionBudget} 的
 *       保护生态分类（{@code protect.*}），落盘 {@code protect_daily_budget.json}；</li>
 *   <li>节拍：最小间隔 500ms + 250ms 稳定抖动；原 300/500ms 停留由 {@link #pause(long)} 补足；</li>
 *   <li>循环守卫：单轮 600 次请求上限、同 key 尝试上限（逐项目兑换与查询最宽、合种次之、
 *       列表收紧）；</li>
 *   <li>熔断：连续 3 次失败、风控（1009/操作频繁）、繁忙（102）、终态（参数非法/活动结束/未开通）、
 *       不支持 RPC（400000040）立即停本轮；</li>
 *   <li>结果分级：委托 {@link ProtectResultPolicy} 保留保护生态业务口径，再映射到共享
 *       {@link MemberResultPolicy.Outcome}。单项目「已达上限 / 次数已满 / 能量不足」按已完成收尾、
 *       不熔断整轮——同一轮还有其它保护地、海洋与合种要继续；{@code serverGuardReplay} 本地冷却回放
 *       豁免为 {@code ALREADY_DONE}。</li>
 * </ul>
 *
 * <p>用法：每轮入口（{@link ProtectEcology#run()}）调 {@link #beginRound()}；RPC 前
 * {@link #allow(String, String)}；RPC 后 {@link #record(String)}；循环里用 {@link #isStopped()} 提前退出。
 */
public final class ProtectEcologyRequestGate {

    /** 单轮最多请求次数（覆盖合种逐条、森林/保护地/护林员/海洋循环、碳中和与 PK 古树）。 */
    private static final int MAX_ROUND_REQUESTS = 600;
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
            "protectEcology",
            new MemberActionPacer(MAX_ROUND_REQUESTS, MIN_INTERVAL_MS, JITTER_MS, MAX_CONSECUTIVE_FAILURES),
            new MemberLoopGuard(MAX_ROUND_REQUESTS, 16, DEFAULT_MAX_ATTEMPTS_PER_KEY,
                    MAX_CONSECUTIVE_FAILURES, 3),
            ProtectEcologyBudget::consume);

    private ProtectEcologyRequestGate() {
    }

    /** 每轮开头调用：重置节拍与守卫，并校验业务日预算。 */
    public static void beginRound() {
        GATE.beginRound();
        ProtectEcologyBudget.roll();
    }

    /** 当前是否已熔断（风控 / 繁忙 / 终态 / 不支持 / 连续失败 / 单轮预算耗尽）。 */
    public static boolean isStopped() {
        return GATE.isStopped();
    }

    /**
     * 请求前门控：未熔断 + 同 key 本轮尝试未超上限 + 对应分类每日预算未超限。
     *
     * @param key      RPC 路径 + 关键参数（projectId / cooperationId / activityId / cultivationCode 等）
     * @param category {@code MemberActionBudget.CAT_PROTECT_*} 分类
     */
    public static boolean allow(String key, String category) {
        return !GATE.isStopped()
                && GATE.tryRequest(key, maxAttemptsFor(category))
                && GATE.consumeBudget(category);
    }

    /**
     * 同 key 单轮尝试上限：逐项目兑换与查询（森林/保护地/护林员/海洋循环里同一 projectId 反复
     * query+exchange）最宽；合种与海洋兑换中等；碳中和/PK 按级数收紧；列表与其它默认最紧。
     */
    static int maxAttemptsFor(String category) {
        if (MemberActionBudget.CAT_PROTECT_EXCHANGE.equals(category)) {
            return 60;
        }
        if (MemberActionBudget.CAT_PROTECT_TREE.equals(category)) {
            return 60;
        }
        if (MemberActionBudget.CAT_PROTECT_OCEAN.equals(category)) {
            return 60;
        }
        if (MemberActionBudget.CAT_PROTECT_OCEANEX.equals(category)) {
            return 60;
        }
        if (MemberActionBudget.CAT_PROTECT_COOP.equals(category)) {
            return 40;
        }
        if (MemberActionBudget.CAT_PROTECT_COOPWATER.equals(category)) {
            return 40;
        }
        if (MemberActionBudget.CAT_PROTECT_CARBON.equals(category)) {
            return 30;
        }
        if (MemberActionBudget.CAT_PROTECT_PK.equals(category)) {
            return 30;
        }
        if (MemberActionBudget.CAT_PROTECT_HOME.equals(category)) {
            return 20;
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
     * 保护生态响应分级：委托 {@link ProtectResultPolicy#classify(JSONObject)} 保留业务口径并
     * 映射到共享 {@link MemberResultPolicy.Outcome}；策略未覆盖的终态/不支持/`success=true` 等
     * 由共享分级兜底。
     *
     * <p>单项目上限（已达上限/次数已满/今日已满）与能量不足只停当前项目，按已完成收尾，
     * 不熔断整轮——同一轮还要继续其它保护地、海洋与合种。
     */
    static MemberResultPolicy.Outcome classify(JSONObject jo) {
        if (jo == null) {
            return MemberResultPolicy.Outcome.UNKNOWN;
        }
        // ServerGuard 本地冷却回放：没有真正打到服务端，不得当成一次新的失败去累计熔断
        if (jo.optBoolean("serverGuardReplay", false)) {
            return MemberResultPolicy.Outcome.ALREADY_DONE;
        }
        ProtectResultPolicy.Outcome policy = ProtectResultPolicy.classify(jo);
        MemberResultPolicy.Outcome mapped = toShared(policy);
        if (mapped != MemberResultPolicy.Outcome.UNKNOWN) {
            return mapped;
        }
        MemberResultPolicy.Outcome shared = MemberResultPolicy.classify(jo);
        // 保护生态的配额是逐项目/逐活动的：命中上限只停该项，不熔断整轮
        if (shared == MemberResultPolicy.Outcome.QUOTA_LIMIT) {
            return MemberResultPolicy.Outcome.ALREADY_DONE;
        }
        return shared;
    }

    /**
     * 保留保护生态的成功/幂等/单项目上限/能量不足/风控/繁忙/可重试语义：
     * 上限与能量不足按已完成收尾、不熔断整轮（与 {@link ProtectResultPolicy#shouldStopRound} 一致），
     * 风控与繁忙立即停本轮。
     */
    static MemberResultPolicy.Outcome toShared(ProtectResultPolicy.Outcome outcome) {
        if (outcome == null) {
            return MemberResultPolicy.Outcome.UNKNOWN;
        }
        switch (outcome) {
            case SUCCESS:
                return MemberResultPolicy.Outcome.SUCCESS;
            case ALREADY_DONE:
                return MemberResultPolicy.Outcome.ALREADY_DONE;
            case QUOTA_FULL:
            case ENERGY_LACK:
                return MemberResultPolicy.Outcome.ALREADY_DONE;
            case RISK_CONTROL:
                return MemberResultPolicy.Outcome.RISK_CONTROL;
            case SERVER_BUSY:
                return MemberResultPolicy.Outcome.SERVER_BUSY;
            case RETRYABLE:
                return MemberResultPolicy.Outcome.RETRYABLE;
            case UNKNOWN:
            default:
                return MemberResultPolicy.Outcome.UNKNOWN;
        }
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
     * 兼容原调用点的业务等待（浇水/兑换循环 300~500ms 停留）：先走统一节拍，再补足原有更大间隔；
     * 已熔断时立即返回，避免熔断后仍空等长时间。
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
