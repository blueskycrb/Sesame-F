package io.github.daqinshihuang.sesame.model.task.antStall;

import org.json.JSONObject;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionPacer;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberLoopGuard;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberRequestGate;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 蚂蚁新村（antStall）统一请求闸门。
 *
 * <p>此前新村的节奏由调用点各自决定：固定 {@code TimeUtil.sleep(2000/5000/800)}、
 * {@code TaskRateLimiter.await(..., 1000)} 与 {@code Coffee} 混用，没有每日上限、没有单轮请求预算、
 * 也没有按分类的结果熔断；好友召回、任务探针重拉、贴罚单 50 人兜底、开关摊与邀请等场景，
 * 遇到 102/1009/次数上限后仍会按原节奏继续打。
 *
 * <p>本闸门把整包新村 RPC（{@link AntStallRpcCall} 的每个方法）统一纳入：
 * <ul>
 *   <li>每日预算：按 RPC 方法映射到 {@code MemberActionBudget} 的新村分类（{@code stall.*}），
 *       落盘 {@code antstall_daily_budget.json}；</li>
 *   <li>节拍：最小间隔 350ms + 250ms 稳定抖动；调用点原有的大间隔由 {@link #pause(long)} 补足；</li>
 *   <li>循环守卫：单轮 160 次请求上限、同 key 尝试上限（任务探针放宽、好友/写动作收紧）；</li>
 *   <li>熔断：连续 3 次失败、风控（1009）、次数上限、繁忙（102）、终态（1004）时立即停；</li>
 *   <li>结果分级：复用 {@link StallResultPolicy}，好友未注册按成功口径收尾，空响应/非 JSON 按可重试。</li>
 * </ul>
 *
 * <p>用法：每轮入口（{@link AntStall#run()}）调 {@link #beginRound()}；RPC 前
 * {@link #allow(String, String)}；RPC 后 {@link #record(String)}；循环里用 {@link #isStopped()} 提前退出。
 */
public final class StallRequestGate {

    /** 单轮最多请求次数（覆盖主页、好友遍历、任务、摆摊、肥料、捐赠、罚单与助力）。 */
    private static final int MAX_ROUND_REQUESTS = 160;
    /** 最小请求间隔（毫秒）。 */
    private static final long MIN_INTERVAL_MS = 350L;
    /** 抖动幅度（毫秒）：稳定伪随机，避免机械固定节奏。 */
    private static final long JITTER_MS = 250L;
    /** 连续失败熔断阈值。 */
    private static final int MAX_CONSECUTIVE_FAILURES = 3;
    /** 同 key 单轮最多尝试次数（默认值；分类放宽/收紧见 {@link #maxAttemptsFor(String)}）。 */
    private static final int DEFAULT_MAX_ATTEMPTS_PER_KEY = 4;

    /** 全局闸门：单进程单实例，跨轮由 {@link #beginRound()} 重置。 */
    private static final MemberRequestGate GATE = new MemberRequestGate(
            "antStall",
            new MemberActionPacer(MAX_ROUND_REQUESTS, MIN_INTERVAL_MS, JITTER_MS, MAX_CONSECUTIVE_FAILURES),
            new MemberLoopGuard(MAX_ROUND_REQUESTS, 20, DEFAULT_MAX_ATTEMPTS_PER_KEY,
                    MAX_CONSECUTIVE_FAILURES, 3),
            StallBudget::consume,
            null,
            // 自家主页是新村唯一入口：读不到时 run() 直接返回，整轮 0 秒结束
            new java.util.HashSet<>(java.util.Collections.singletonList("com.alipay.antstall.self.home")));

    private StallRequestGate() {
    }

    /** 每轮开头调用：重置节拍与守卫，并校验业务日预算。 */
    public static void beginRound() {
        GATE.beginRound();
        StallBudget.roll();
    }

    /** 当前是否已熔断（风控 / 上限 / 连续失败 / 单轮预算耗尽）。 */
    public static boolean isStopped() {
        return GATE.isStopped();
    }

    /**
     * 请求前门控：未熔断 + 同 key 本轮尝试未超上限 + 对应分类每日预算未超限。
     *
     * @param key      RPC 方法 + 关键参数（如 taskType / friendUserId / shopId / projectId）
     * @param category {@code MemberActionBudget.CAT_STALL_*} 分类
     */
    public static boolean allow(String key, String category) {
        return !GATE.isStopped()
                && GATE.tryRequest(key, maxAttemptsFor(category))
                && (GATE.isCore(key, category) || GATE.consumeBudget(category));
    }

    /**
     * 同 key 单轮尝试上限：任务分类放宽（{@code TaskAttemptPolicy.probeByList} 同轮会多次重拉
     * 任务列表复核状态），好友主页允许多次（摆摊选友与贴罚单都会查同一好友），
     * 公益捐赠收紧（一封一捐，重复请求无意义）。
     */
    static int maxAttemptsFor(String category) {
        if (MemberActionBudget.CAT_STALL_TASK.equals(category)) {
            return 24;
        }
        if (MemberActionBudget.CAT_STALL_FRIEND.equals(category)) {
            return 6;
        }
        if (MemberActionBudget.CAT_STALL_PROJECT.equals(category)) {
            return 3;
        }
        return DEFAULT_MAX_ATTEMPTS_PER_KEY;
    }

    /** 登记一次响应文本：按新村结果分级映射后驱动熔断；空响应按可重试。 */
    public static void record(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            GATE.record(MemberResultPolicy.Outcome.RETRYABLE);
            return;
        }
        try {
            GATE.record(toMemberOutcome(StallResultPolicy.classify(new JSONObject(raw))));
        } catch (Throwable t) {
            GATE.record(MemberResultPolicy.Outcome.UNKNOWN);
        }
    }

    /** 直接按新村结果分级登记（供已有分级结果的调用点复用）。 */
    public static void record(StallResultPolicy.Outcome outcome) {
        GATE.record(toMemberOutcome(outcome));
    }

    /** 登记一次请求异常（网络 / 超时 / 解析失败等）：按可重试登记，连续异常同样熔断。 */
    public static void recordFailure() {
        GATE.record(MemberResultPolicy.Outcome.RETRYABLE);
    }

    /** 新村结果分级 → 通用闸门分级；好友未注册属常态，按成功口径收尾不累计失败。 */
    static MemberResultPolicy.Outcome toMemberOutcome(StallResultPolicy.Outcome outcome) {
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
            case UNREGISTERED:
                return MemberResultPolicy.Outcome.SUCCESS;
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

    /** 熔断原因（日志用）：节拍器原因 / 循环守卫原因。 */
    public static String stopDetail() {
        return GATE.pacerStopReason() + "/" + GATE.guardStopReason();
    }
}
