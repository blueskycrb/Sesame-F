package io.github.daqinshihuang.sesame.model.task.antSports;

import org.json.JSONObject;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionPacer;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberLoopGuard;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberRequestGate;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 运动中心（antSports）统一请求闸门。
 *
 * <p>此前运动的节奏由调用点各自决定：固定 {@code TimeUtil.sleep(200/500/1000/2000/7000)}、
 * 俱乐部训练/抢购/气泡与健康岛能量泵/建岛的循环只靠业务标记兜底，没有每日上限、没有单轮请求预算、
 * 也没有按分类的结果熔断；命中 1009 之前仍会一轮轮重试，风控后又连带只读查询一起被拦。
 *
 * <p>本闸门把整包运动 RPC（{@link AntSportsRpcCall} 的每个方法）统一纳入：
 * <ul>
 *   <li>每日预算：按 RPC 方法映射到 {@code MemberActionBudget} 的运动分类（{@code sports.*}），
 *       落盘 {@code antsports_daily_budget.json}；</li>
 *   <li>节拍：最小间隔 350ms + 250ms 稳定抖动；调用点原有的大间隔由 {@link #pause(long)} 补足；</li>
 *   <li>循环守卫：单轮 220 次请求上限、同 key 尝试上限（任务/俱乐部/健康岛放宽，主页/其它收紧）；</li>
 *   <li>熔断：连续 3 次失败、风控（1009）、次数上限、繁忙（102）时立即停；</li>
 *   <li>结果分级：复用 {@link SportsResultPolicy}，幂等「已签到/已领完」按成功口径收尾。</li>
 * </ul>
 *
 * <p>用法：每轮入口（{@link AntSports#run()}）调 {@link #beginRound()}；RPC 前
 * {@link #allow(String, String)}；RPC 后 {@link #record(String)}；循环里用 {@link #isStopped()} 提前退出。
 */
public final class SportsRequestGate {

    /** 单轮最多请求次数（覆盖主页、任务、行走、公益捐步、文体中心、俱乐部与健康岛循环）。 */
    private static final int MAX_ROUND_REQUESTS = 220;
    /** 最小请求间隔（毫秒）。 */
    private static final long MIN_INTERVAL_MS = 350L;
    /** 抖动幅度（毫秒）：稳定伪随机，避免机械固定节奏。 */
    private static final long JITTER_MS = 250L;
    /** 连续失败熔断阈值。 */
    private static final int MAX_CONSECUTIVE_FAILURES = 3;
    /** 同 key 单轮最多尝试次数（默认值；分类放宽/收紧见 {@link #maxAttemptsFor(String)}）。 */
    private static final int DEFAULT_MAX_ATTEMPTS_PER_KEY = 6;

    /** 全局闸门：单进程单实例，跨轮由 {@link #beginRound()} 重置。 */
    private static final MemberRequestGate GATE = new MemberRequestGate(
            "antSports",
            new MemberActionPacer(MAX_ROUND_REQUESTS, MIN_INTERVAL_MS, JITTER_MS, MAX_CONSECUTIVE_FAILURES),
            new MemberLoopGuard(MAX_ROUND_REQUESTS, 20, DEFAULT_MAX_ATTEMPTS_PER_KEY,
                    MAX_CONSECUTIVE_FAILURES, 3),
            SportsBudget::consume,
            null,
            // 步数上报是运动中心的唯一入口：本接口被预算拦下时 run() 直接 return，
            // 整轮 0 秒结束（日志只剩「行走路线/120 已达上限」+「执行结束-运动，耗时0秒」）。
            new java.util.HashSet<>(java.util.Collections.singletonList("alipay.antsports.steps.query")));

    private SportsRequestGate() {
    }

    /** 每轮开头调用：重置节拍与守卫，并校验业务日预算。 */
    public static void beginRound() {
        GATE.beginRound();
        SportsBudget.roll();
    }

    /** 当前是否已熔断（风控 / 上限 / 连续失败 / 单轮预算耗尽）。 */
    public static boolean isStopped() {
        return GATE.isStopped();
    }

    /**
     * 请求前门控：未熔断 + 同 key 本轮尝试未超上限 + 对应分类每日预算未超限。
     *
     * <p>步数上报（{@code alipay.antsports.steps.query}）是唯一入口，不吃每日预算，
     * 否则「行走路线」打满后整轮 0 秒结束、当天再也不动。
     *
     * @param key      RPC 方法 + 关键参数（如 taskId / pathId / mapId / roomId / bubbleId）
     * @param category {@code MemberActionBudget.CAT_SPORTS_*} 分类
     */
    public static boolean allow(String key, String category) {
        return !GATE.isStopped()
                && GATE.tryRequest(key, maxAttemptsFor(category))
                && (GATE.isCore(key, category) || GATE.consumeBudget(category));
    }

    /**
     * 同 key 单轮尝试上限：任务/行走/俱乐部/健康岛分类放宽（任务复核与探针同轮多次重拉、同行循环多步、
     * 俱乐部按成员/房间逐个处理、健康岛建岛/能量泵按地图循环）；主页有快照缓存、其它收紧。
     */
    static int maxAttemptsFor(String category) {
        if (MemberActionBudget.CAT_SPORTS_TASK.equals(category)) {
            return 30;
        }
        if (MemberActionBudget.CAT_SPORTS_WALK.equals(category)) {
            return 12;
        }
        if (MemberActionBudget.CAT_SPORTS_DONATE.equals(category)) {
            return 12;
        }
        if (MemberActionBudget.CAT_SPORTS_MAP.equals(category)) {
            return 12;
        }
        if (MemberActionBudget.CAT_SPORTS_CLUB.equals(category)) {
            return 60;
        }
        if (MemberActionBudget.CAT_SPORTS_ISLAND.equals(category)) {
            return 40;
        }
        if (MemberActionBudget.CAT_SPORTS_ITEM.equals(category)) {
            return 6;
        }
        if (MemberActionBudget.CAT_SPORTS_HOME.equals(category)) {
            return 8;
        }
        return DEFAULT_MAX_ATTEMPTS_PER_KEY;
    }

    /** 登记一次响应文本：按运动结果分级映射后驱动熔断；空响应按可重试。 */
    public static void record(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            GATE.record(MemberResultPolicy.Outcome.RETRYABLE);
            return;
        }
        try {
            GATE.record(toMemberOutcome(SportsResultPolicy.classify(new JSONObject(raw))));
        } catch (Throwable t) {
            GATE.record(MemberResultPolicy.Outcome.UNKNOWN);
        }
    }

    /** 直接按运动结果分级登记（供已有分级结果的调用点复用）。 */
    public static void record(SportsResultPolicy.Outcome outcome) {
        GATE.record(toMemberOutcome(outcome));
    }

    /** 登记一次请求异常（网络 / 超时 / 解析失败等）：按可重试登记，连续异常同样熔断。 */
    public static void recordFailure() {
        GATE.record(MemberResultPolicy.Outcome.RETRYABLE);
    }

    /** 运动结果分级 → 通用闸门分级；幂等已完成按成功口径收尾，不累计失败。 */
    static MemberResultPolicy.Outcome toMemberOutcome(SportsResultPolicy.Outcome outcome) {
        if (outcome == null) {
            return MemberResultPolicy.Outcome.UNKNOWN;
        }
        switch (outcome) {
            case SUCCESS:
                return MemberResultPolicy.Outcome.SUCCESS;
            case ALREADY_DONE:
                return MemberResultPolicy.Outcome.ALREADY_DONE;
            case QUOTA_LIMIT:
                return MemberResultPolicy.Outcome.QUOTA_LIMIT;
            case RISK_CONTROL:
                return MemberResultPolicy.Outcome.RISK_CONTROL;
            case SERVER_BUSY:
                return MemberResultPolicy.Outcome.SERVER_BUSY;
            case RETRYABLE:
                return MemberResultPolicy.Outcome.RETRYABLE;
            case TERMINAL:
                return MemberResultPolicy.Outcome.TERMINAL;
            case UNSUPPORTED:
                return MemberResultPolicy.Outcome.UNSUPPORTED;
            case UNKNOWN:
            default:
                return MemberResultPolicy.Outcome.UNKNOWN;
        }
    }

    /** 等待到下一次可请求（统一节拍）；已熔断时不等待。 */
    public static void sleep() {
        GATE.sleep();
    }

    /**
     * 兼容原调用点的业务等待：先走统一节拍，再补足用户/业务配置的更大间隔；
     * 已熔断时立即返回，避免熔断后仍空等。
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

    /**
     * 行走步频的纯等待分片：按人类步频等待（每片最长 5s 以便任务作废及时退出）。
     * 不叠加最小请求间隔，也不因熔断跳过——步频补偿必须足额等待，否则限速失真。
     */
    public static void waitSlice(long slice) {
        if (slice > 0) {
            TimeUtil.sleep(slice);
        }
    }

    /** 熔断原因（日志用）：节拍器原因 / 循环守卫原因。 */
    public static String stopDetail() {
        return GATE.pacerStopReason() + "/" + GATE.guardStopReason();
    }
}
