package io.github.daqinshihuang.sesame.model.task.antOcean;

import org.json.JSONObject;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionPacer;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberLoopGuard;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberRequestGate;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 神奇海洋（antOcean）统一请求闸门。
 *
 * <p>此前海洋的节奏由调用点各自决定：固定 {@code TimeUtil.sleep(800/500)}、
 * {@code TaskRateLimiter.await("AntOcean.*", 500~1000)} 混用，没有每日上限、没有单轮请求预算、
 * 也没有按分类的结果熔断；排行翻页补标记、好友逐个清理、万能拼图翻页、摸鱼循环、任务探针重拉，
 * 遇到 102/1009/次数上限后仍会按原节奏继续打。
 *
 * <p>本闸门把整包海洋 RPC（{@link AntOceanRpcCall} 的每个方法）统一纳入：
 * <ul>
 *   <li>每日预算：按 RPC 方法映射到 {@code MemberActionBudget} 的海洋分类（{@code ocean.*}），
 *       落盘 {@code antocean_daily_budget.json}；</li>
 *   <li>节拍：最小间隔 350ms + 250ms 稳定抖动；调用点原有的大间隔由 {@link #pause(long)} 补足；</li>
 *   <li>循环守卫：单轮 360 次请求上限、同 key 尝试上限（任务探针/摸鱼循环放宽，主页收紧）；</li>
 *   <li>熔断：连续 3 次失败、风控（1009）、次数上限、繁忙（102）时立即停；</li>
 *   <li>结果分级：复用 {@link OceanResultPolicy}，幂等「已领取/已清理」按成功口径收尾。</li>
 * </ul>
 *
 * <p>用法：每轮入口（{@link AntOcean#run()}）调 {@link #beginRound()}；RPC 前
 * {@link #allow(String, String)}；RPC 后 {@link #record(String)}；循环里用 {@link #isStopped()} 提前退出。
 */
public final class OceanRequestGate {

    /** 单轮最多请求次数（覆盖主页、排行翻页、任务、复刻、拼图翻页、答题与摸鱼循环）。 */
    private static final int MAX_ROUND_REQUESTS = 360;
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
            "antOcean",
            new MemberActionPacer(MAX_ROUND_REQUESTS, MIN_INTERVAL_MS, JITTER_MS, MAX_CONSECUTIVE_FAILURES),
            new MemberLoopGuard(MAX_ROUND_REQUESTS, 20, DEFAULT_MAX_ATTEMPTS_PER_KEY,
                    MAX_CONSECUTIVE_FAILURES, 3),
            OceanBudget::consume,
            null,
            new java.util.HashSet<>(java.util.Arrays.asList(
                    "alipay.antocean.ocean.h5.queryOceanStatus",
                    "alipay.antocean.ocean.h5.queryHomePage",
                    "alipay.antocean.ocean.h5.cleanOcean")));

    private OceanRequestGate() {
    }

    /** 每轮开头调用：重置节拍与守卫，并校验业务日预算。 */
    public static void beginRound() {
        GATE.beginRound();
        OceanBudget.roll();
    }

    /** 当前是否已熔断（风控 / 上限 / 连续失败 / 单轮预算耗尽）。 */
    public static boolean isStopped() {
        return GATE.isStopped();
    }

    /**
     * 请求前门控：未熔断 + 同 key 本轮尝试未超上限 + 对应分类每日预算未超限。
     *
     * <p>状态/首页/清理这三个接口是模块唯一入口：预算打满时若连它们一起拒绝，
     * 整轮会因「读不到状态」直接返回，日志只剩「本轮无操作、RPC 0 次」。故它们不吃每日预算。
     *
     * @param key      RPC 方法 + 关键参数（如 taskType / userId / pageNum / imageId）
     * @param category {@code MemberActionBudget.CAT_OCEAN_*} 分类
     */
    public static boolean allow(String key, String category) {
        return !GATE.isStopped()
                && GATE.tryRequest(key, maxAttemptsFor(category))
                && (GATE.isCore(key, category) || GATE.consumeBudget(category));
    }

    /**
     * 同 key 单轮尝试上限：任务/复刻分类放宽（{@code TaskAttemptPolicy.probeByList} 同轮会多次重拉
     * 任务列表复核状态）；好友分类放宽（清理自己海域按垃圾数逐个清理、帮清理批量补标记）；
     * 拼图分类放宽（翻页列表与同一鱼多条拼图替换）；摸鱼分类大幅放宽（摸鱼循环最多 200 次同 key）。
     */
    static int maxAttemptsFor(String category) {
        if (MemberActionBudget.CAT_OCEAN_TASK.equals(category)) {
            // 海洋任务列表探针每次完成/领奖后都会重拉列表核对；单轮 17+ 个任务各核对一次就会超过原先的 24 次，
            // 结果最后一个任务完成上报成功后被同 key 上限挡掉探针，领奖直接漏掉。
            // 放宽到每日预算同量级，真正兜底交给每日预算（ocean.task=160）与节流。
            return 240;
        }
        if (MemberActionBudget.CAT_OCEAN_REPLICA.equals(category)) {
            return 120;
        }
        if (MemberActionBudget.CAT_OCEAN_ANTFISH_TASK.equals(category)) {
            return 120;
        }
        if (MemberActionBudget.CAT_OCEAN_FRIEND.equals(category)) {
            return 30;
        }
        if (MemberActionBudget.CAT_OCEAN_PROP.equals(category)) {
            return 60;
        }
        if (MemberActionBudget.CAT_OCEAN_ANTFISH.equals(category)) {
            return 220;
        }
        if (MemberActionBudget.CAT_OCEAN_HOME.equals(category)) {
            return 8;
        }
        if (MemberActionBudget.CAT_OCEAN_ANSWER.equals(category)) {
            return 3;
        }
        return DEFAULT_MAX_ATTEMPTS_PER_KEY;
    }

    /** 登记一次响应文本：按海洋结果分级映射后驱动熔断；空响应按可重试。 */
    public static void record(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            GATE.record(MemberResultPolicy.Outcome.RETRYABLE);
            return;
        }
        try {
            GATE.record(toMemberOutcome(OceanResultPolicy.classify(new JSONObject(raw))));
        } catch (Throwable t) {
            GATE.record(MemberResultPolicy.Outcome.UNKNOWN);
        }
    }

    /** 直接按海洋结果分级登记（供已有分级结果的调用点复用）。 */
    public static void record(OceanResultPolicy.Outcome outcome) {
        GATE.record(toMemberOutcome(outcome));
    }

    /** 登记一次请求异常（网络 / 超时 / 解析失败等）：按可重试登记，连续异常同样熔断。 */
    public static void recordFailure() {
        GATE.record(MemberResultPolicy.Outcome.RETRYABLE);
    }

    /** 海洋结果分级 → 通用闸门分级；幂等已完成按成功口径收尾，不累计失败。 */
    static MemberResultPolicy.Outcome toMemberOutcome(OceanResultPolicy.Outcome outcome) {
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
