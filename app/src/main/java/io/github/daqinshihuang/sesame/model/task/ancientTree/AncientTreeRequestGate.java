package io.github.daqinshihuang.sesame.model.task.ancientTree;

import org.json.JSONObject;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionPacer;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberLoopGuard;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberRequestGate;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 古树保护（ancientTree）统一请求闸门。
 *
 * <p>此前古树保护只有 {@code Status.canAncientTreeToday/ancientTreeToday} 的每日城市级去重与
 * {@code currentEnergy < protectExpense} 的本地能量判断，网络层没有任何统一门控：首页、区县详情、
 * 项目详情与保护四处请求全部直连 {@code ApplicationHook.requestString}，4 处固定 sleep 自己控节奏。
 * 一旦命中风控（1009）或服务端上限，城市 / 区县 / 古树三层循环仍会继续请求。
 *
 * <p>本闸门把古树全部 RPC（{@link AncientTreeRpcCall} 5 个接口）纳入：
 * <ul>
 *   <li>每日预算：按接口路径映射到 {@code MemberActionBudget} 的古树分类（{@code tree.*}），
 *       落盘 {@code ancient_tree_daily_budget.json}；</li>
 *   <li>节拍：最小间隔 500ms + 250ms 稳定抖动；原 200/500/1000ms 停留由 {@link #pause(long)} 补足；</li>
 *   <li>循环守卫：单轮 300 次请求上限、同 key 尝试上限（逐项目详情/保护最宽、区县次之、首页与兑换收紧）；</li>
 *   <li>熔断：连续 3 次失败、风控（1009/操作频繁）、繁忙（102）、终态（参数非法/活动结束/不支持 RPC）
 *       立即停本轮；</li>
 *   <li>结果分级：委托 {@link AncientTreeResultPolicy} 保留古树业务口径，再映射到共享
 *       {@link MemberResultPolicy.Outcome}。单项目「已达上限 / 次数已满 / 能量不足」按已完成收尾、
 *       不熔断整轮；{@code serverGuardReplay} 本地冷却回放豁免为 {@code ALREADY_DONE}。</li>
 * </ul>
 *
 * <p>用法：每轮入口（{@link AncientTree#run()}）调 {@link #beginRound()}；RPC 前
 * {@link #allow(String, String)}；RPC 后 {@link #record(String)}；循环里用 {@link #isStopped()} 提前退出。
 */
public final class AncientTreeRequestGate {

    /** 单轮最多请求次数（覆盖城市 / 区县 / 古树三层循环）。 */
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
            "ancientTree",
            new MemberActionPacer(MAX_ROUND_REQUESTS, MIN_INTERVAL_MS, JITTER_MS, MAX_CONSECUTIVE_FAILURES),
            new MemberLoopGuard(MAX_ROUND_REQUESTS, 16, DEFAULT_MAX_ATTEMPTS_PER_KEY,
                    MAX_CONSECUTIVE_FAILURES, 3),
            AncientTreeBudget::consume);

    private AncientTreeRequestGate() {
    }

    /** 每轮开头调用：重置节拍与守卫，并校验业务日预算。 */
    public static void beginRound() {
        GATE.beginRound();
        AncientTreeBudget.roll();
    }

    /** 当前是否已熔断（风控 / 繁忙 / 终态 / 连续失败 / 单轮预算耗尽）。 */
    public static boolean isStopped() {
        return GATE.isStopped();
    }

    /**
     * 请求前门控：未熔断 + 同 key 本轮尝试未超上限 + 对应分类每日预算未超限。
     *
     * @param key      RPC 路径 + 关键参数（districtCode / projectId / selectCityCode 等）
     * @param category {@code MemberActionBudget.CAT_TREE_*} 分类
     */
    public static boolean allow(String key, String category) {
        return !GATE.isStopped()
                && GATE.tryRequest(key, maxAttemptsFor(category))
                && GATE.consumeBudget(category);
    }

    /**
     * 同 key 单轮尝试上限：逐项目详情与保护最宽（同一 projectId 可能被多轮/重试访问），
     * 区县次之，首页与兑换列表收紧，其它默认最紧。
     */
    static int maxAttemptsFor(String category) {
        if (MemberActionBudget.CAT_TREE_PROJECT.equals(category)) {
            return 30;
        }
        if (MemberActionBudget.CAT_TREE_PROTECT.equals(category)) {
            return 30;
        }
        if (MemberActionBudget.CAT_TREE_DISTRICT.equals(category)) {
            return 20;
        }
        if (MemberActionBudget.CAT_TREE_HOME.equals(category)) {
            return 10;
        }
        if (MemberActionBudget.CAT_TREE_EXCHANGE.equals(category)) {
            return 10;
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
     * 古树响应分级：委托 {@link AncientTreeResultPolicy#classify(JSONObject)} 保留业务口径并
     * 映射到共享 {@link MemberResultPolicy.Outcome}；策略未覆盖的 `success=true` 等由共享分级兜底。
     *
     * <p>单项目上限（已达上限/次数已满/今日已满）与能量不足只停当前项目，按已完成收尾，
     * 不熔断整轮——同一轮还要继续其它区县与古树。
     */
    static MemberResultPolicy.Outcome classify(JSONObject jo) {
        if (jo == null) {
            return MemberResultPolicy.Outcome.UNKNOWN;
        }
        // ServerGuard 本地冷却回放：没有真正打到服务端，不得当成一次新的失败去累计熔断
        if (jo.optBoolean("serverGuardReplay", false)) {
            return MemberResultPolicy.Outcome.ALREADY_DONE;
        }
        AncientTreeResultPolicy.Outcome policy = AncientTreeResultPolicy.classify(jo);
        MemberResultPolicy.Outcome mapped = toShared(policy);
        if (mapped != MemberResultPolicy.Outcome.UNKNOWN) {
            return mapped;
        }
        MemberResultPolicy.Outcome shared = MemberResultPolicy.classify(jo);
        // 古树的配额是逐项目/逐城市的：命中上限只停该项，不熔断整轮
        if (shared == MemberResultPolicy.Outcome.QUOTA_LIMIT) {
            return MemberResultPolicy.Outcome.ALREADY_DONE;
        }
        return shared;
    }

    /**
     * 保留古树的成功/幂等/单项目上限/能量不足/风控/繁忙/可重试/终态语义：
     * 上限与能量不足按已完成收尾、不熔断整轮，风控/繁忙/终态立即停本轮。
     */
    static MemberResultPolicy.Outcome toShared(AncientTreeResultPolicy.Outcome outcome) {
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
            case TERMINAL:
                return MemberResultPolicy.Outcome.TERMINAL;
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
     * 兼容原调用点的业务等待（各层循环 200~1000ms 停留）：先走统一节拍，再补足原有更大间隔；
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
