package io.github.daqinshihuang.sesame.model.task.antDodo;

import org.json.JSONObject;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionPacer;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberLoopGuard;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberRequestGate;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 神奇物种（antDodo）统一请求闸门。
 *
 * <p>此前物种的节奏由调用点各自决定：固定 {@code TimeUtil.sleep(1500/800/500)} 配合
 * 重试循环、{@code DodoLoopGuard} 只覆盖 propList 一处整表重拉，没有每日上限、
 * 没有单轮请求预算、也没有按分类的结果熔断；图鉴翻页统计、万能卡翻页、勋章合成翻页、
 * 帮抽循环、赠卡循环遇到 102/1009/次数上限后仍会按原节奏继续打。
 *
 * <p>本闸门把整包物种 RPC（{@link AntDodoRpcCall} 的每个方法）统一纳入：
 * <ul>
 *   <li>每日预算：按 RPC 方法映射到 {@code MemberActionBudget} 的物种分类（{@code dodo.*}），
 *       落盘 {@code antdodo_daily_budget.json}；</li>
 *   <li>节拍：最小间隔 350ms + 250ms 稳定抖动；调用点原有的大间隔由 {@link #pause(long)} 补足；</li>
 *   <li>循环守卫：单轮 300 次请求上限、同 key 尝试上限（任务探针/图鉴/道具/赠卡放宽，主页/好友收紧）；</li>
 *   <li>熔断：连续 3 次失败、风控（1009）、次数上限、繁忙（102）时立即停；</li>
 *   <li>结果分级：复用 {@link DodoResultPolicy}，幂等「已领取/已抽完」按成功口径收尾。</li>
 * </ul>
 *
 * <p>用法：每轮入口（{@link AntDodo#run()}）调 {@link #beginRound()}；RPC 前
 * {@link #allow(String, String)}；RPC 后 {@link #record(String)}；循环里用 {@link #isStopped()} 提前退出。
 */
public final class DodoRequestGate {

    /** 单轮最多请求次数（覆盖主页、任务、道具、图鉴翻页、赠卡、刮卡与帮抽循环）。 */
    private static final int MAX_ROUND_REQUESTS = 300;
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
            "antDodo",
            new MemberActionPacer(MAX_ROUND_REQUESTS, MIN_INTERVAL_MS, JITTER_MS, MAX_CONSECUTIVE_FAILURES),
            new MemberLoopGuard(MAX_ROUND_REQUESTS, 20, DEFAULT_MAX_ATTEMPTS_PER_KEY,
                    MAX_CONSECUTIVE_FAILURES, 3),
            DodoBudget::consume,
            null,
            // 首页是物种唯一入口：读不到时 dodoInfo() 返回 false，整轮 0 秒结束
            new java.util.HashSet<>(java.util.Collections.singletonList("alipay.antdodo.rpc.h5.homePage")));

    private DodoRequestGate() {
    }

    /** 每轮开头调用：重置节拍与守卫，并校验业务日预算。 */
    public static void beginRound() {
        GATE.beginRound();
        DodoBudget.roll();
    }

    /** 当前是否已熔断（风控 / 上限 / 连续失败 / 单轮预算耗尽）。 */
    public static boolean isStopped() {
        return GATE.isStopped();
    }

    /**
     * 请求前门控：未熔断 + 同 key 本轮尝试未超上限 + 对应分类每日预算未超限。
     *
     * @param key      RPC 方法 + 关键参数（如 taskType / bookId / propId / cardInstanceId）
     * @param category {@code MemberActionBudget.CAT_DODO_*} 分类
     */
    public static boolean allow(String key, String category) {
        return !GATE.isStopped()
                && GATE.tryRequest(key, maxAttemptsFor(category))
                && (GATE.isCore(key, category) || GATE.consumeBudget(category));
    }

    /**
     * 同 key 单轮尝试上限：任务分类放宽（{@code TaskAttemptPolicy.probeByDodo} 同轮会多次重拉
     * 任务列表复核状态、{@code queryBookListWithRetry} 失败最多重试 3 次）；图鉴分类放宽（翻页与同图鉴多条替换）；
     * 道具分类放宽（同一道具循环消耗）；赠卡分类大幅放宽（同一张重复卡可连续赠出）；主页收紧（快照缓存已合并同轮多次读）；
     * 好友列表每轮只拉一次。
     */
    static int maxAttemptsFor(String category) {
        if (MemberActionBudget.CAT_DODO_TASK.equals(category)) {
            return 40;
        }
        if (MemberActionBudget.CAT_DODO_BOOK.equals(category)) {
            return 40;
        }
        if (MemberActionBudget.CAT_DODO_PROP.equals(category)) {
            return 40;
        }
        if (MemberActionBudget.CAT_DODO_COLLECT.equals(category)) {
            return 24;
        }
        if (MemberActionBudget.CAT_DODO_GIFT.equals(category)) {
            return 60;
        }
        if (MemberActionBudget.CAT_DODO_CARD.equals(category)) {
            return 12;
        }
        if (MemberActionBudget.CAT_DODO_HOME.equals(category)) {
            return 12;
        }
        if (MemberActionBudget.CAT_DODO_FRIEND.equals(category)) {
            return 4;
        }
        return DEFAULT_MAX_ATTEMPTS_PER_KEY;
    }

    /** 登记一次响应文本：按物种结果分级映射后驱动熔断；空响应按可重试。 */
    public static void record(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            GATE.record(MemberResultPolicy.Outcome.RETRYABLE);
            return;
        }
        try {
            GATE.record(toMemberOutcome(DodoResultPolicy.classify(new JSONObject(raw))));
        } catch (Throwable t) {
            GATE.record(MemberResultPolicy.Outcome.UNKNOWN);
        }
    }

    /** 直接按物种结果分级登记（供已有分级结果的调用点复用）。 */
    public static void record(DodoResultPolicy.Outcome outcome) {
        GATE.record(toMemberOutcome(outcome));
    }

    /** 登记一次请求异常（网络 / 超时 / 解析失败等）：按可重试登记，连续异常同样熔断。 */
    public static void recordFailure() {
        GATE.record(MemberResultPolicy.Outcome.RETRYABLE);
    }

    /** 物种结果分级 → 通用闸门分级；幂等已完成按成功口径收尾，不累计失败。 */
    static MemberResultPolicy.Outcome toMemberOutcome(DodoResultPolicy.Outcome outcome) {
        if (outcome == null) {
            return MemberResultPolicy.Outcome.UNKNOWN;
        }
        switch (outcome) {
            case SUCCESS:
                return MemberResultPolicy.Outcome.SUCCESS;
            case ALREADY_DONE:
                return MemberResultPolicy.Outcome.ALREADY_DONE;
            case QUOTA_FULL:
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
