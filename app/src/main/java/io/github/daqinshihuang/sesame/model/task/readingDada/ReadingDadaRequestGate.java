package io.github.daqinshihuang.sesame.model.task.readingDada;

import org.json.JSONObject;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionPacer;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberLoopGuard;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberRequestGate;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 新村答题（{@code readingDada/ReadingDada}）统一请求闸门。
 *
 * <p>新村答题的获取问题（{@code com.alipay.reading.game.dada.openDailyAnswer.getQuestion}）与
 * 提交答案（{@code ...submitAnswer}）此前经 {@code ReadingDadaRpcCall} 直连
 * {@code ApplicationHook.requestString}，由占用任务循环逐条调用：无每日预算、无统一节拍、
 * 无连续失败熔断——命中风控（1009）或服务端上限后，循环里的后续题目仍会继续打。
 *
 * <p>本闸门把上述请求（经 {@link ReadingDadaRpcCall} 统一入口）纳入：
 * <ul>
 *   <li>每日预算：获取问题 / 提交答案按 {@code MemberActionBudget} 的 {@code reading.*} 分类落盘
 *       {@code reading_dada_daily_budget.json}；</li>
 *   <li>节拍：最小间隔 500ms + 250ms 稳定抖动；</li>
 *   <li>循环守卫：单轮 30 次请求上限、同 key 按分类限次（获取问题 4、提交答案 3）；</li>
 *   <li>熔断：连续 3 次失败、风控（1009 / 验证后继续 / 操作频繁）、繁忙（102）、
 *       终态（参数非法 / 活动结束 / 未开通）、不支持 RPC（400000040）立即停本轮；</li>
 *   <li>结果分级：委托共享 {@link MemberResultPolicy}；已答过 / 已达上限按已完成收尾、
 *       不熔断整轮；{@code serverGuardReplay} 本地冷却回放豁免为 {@code ALREADY_DONE}。</li>
 *   <li>轮次：ReadingDada 是占用任务循环里的静态工具，以「60 秒内无请求即视为新一轮」在
 *       {@link #beginRoundIfIdle()} 自动开轮，避免每进来一道题就重置单轮计数与熔断状态。</li>
 * </ul>
 *
 * <p>用法：{@link ReadingDada#answerQuestion(JSONObject)} 入口调 {@link #beginRoundIfIdle()}；
 * RPC 前 {@link #allow(String, String)}；RPC 后 {@link #record(String)}；步骤间用 {@link #isStopped()} 退出。
 */
public final class ReadingDadaRequestGate {

    /** 单轮最多请求次数（一道题最多获取问题 + 提交答案，覆盖同轮多道题）。 */
    private static final int MAX_ROUND_REQUESTS = 30;
    /** 最小请求间隔（毫秒）。 */
    private static final long MIN_INTERVAL_MS = 500L;
    /** 抖动幅度（毫秒）：稳定伪随机，避免机械固定节奏。 */
    private static final long JITTER_MS = 250L;
    /** 连续失败熔断阈值。 */
    private static final int MAX_CONSECUTIVE_FAILURES = 3;
    /** 同 key 单轮最多尝试次数（默认值；分类放宽/收紧见 {@link #maxAttemptsFor(String)}）。 */
    private static final int DEFAULT_MAX_ATTEMPTS_PER_KEY = 6;
    /** 距上一次请求超过该间隔即视为新一轮（占用任务循环里逐题答题之间通常无长间隔）。 */
    private static final long ROUND_IDLE_RESET_MS = 60_000L;

    /** 全局闸门：单进程单实例，跨轮由 {@link #beginRound()} / {@link #beginRoundIfIdle()} 重置。 */
    private static final MemberRequestGate GATE = new MemberRequestGate(
            "readingDada",
            new MemberActionPacer(MAX_ROUND_REQUESTS, MIN_INTERVAL_MS, JITTER_MS, MAX_CONSECUTIVE_FAILURES),
            new MemberLoopGuard(MAX_ROUND_REQUESTS, 12, DEFAULT_MAX_ATTEMPTS_PER_KEY,
                    MAX_CONSECUTIVE_FAILURES, 3),
            ReadingDadaBudget::consume);

    /** 上一次真正发出请求的时间（毫秒）；用于自动识别新一轮。 */
    private static volatile long lastRequestAt;

    private ReadingDadaRequestGate() {
    }

    /** 入口自动开轮：距上一次请求超过 {@link #ROUND_IDLE_RESET_MS}（或首次调用）时重置并校验预算。 */
    public static void beginRoundIfIdle() {
        long now = System.currentTimeMillis();
        if (lastRequestAt > 0L && now - lastRequestAt < ROUND_IDLE_RESET_MS) {
            return;
        }
        beginRound();
    }

    /** 显式开轮：重置节拍与守卫，并校验业务日预算。 */
    public static void beginRound() {
        GATE.beginRound();
        ReadingDadaBudget.roll();
        lastRequestAt = System.currentTimeMillis();
    }

    /** 当前是否已熔断（风控 / 繁忙 / 终态 / 不支持 / 连续失败 / 单轮预算耗尽）。 */
    public static boolean isStopped() {
        return GATE.isStopped();
    }

    /**
     * 请求前门控：未熔断 + 同 key 本轮尝试未超上限 + 对应分类每日预算未超限。
     *
     * @param key      RPC 路径 + 关键参数（activityId / questionId 等）
     * @param category {@code MemberActionBudget.CAT_RD_*} 分类
     */
    public static boolean allow(String key, String category) {
        if (GATE.isStopped()) {
            return false;
        }
        if (!GATE.tryRequest(key, maxAttemptsFor(category)) || !GATE.consumeBudget(category)) {
            return false;
        }
        lastRequestAt = System.currentTimeMillis();
        return true;
    }

    /** 同 key 单轮尝试上限：获取问题次之，提交答案收紧，其它默认。 */
    static int maxAttemptsFor(String category) {
        if (MemberActionBudget.CAT_RD_QUESTION.equals(category)) {
            return 4;
        }
        if (MemberActionBudget.CAT_RD_ANSWER.equals(category)) {
            return 3;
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
     * 新村答题响应分级：委托共享 {@link MemberResultPolicy}；
     * 已答过 / 已达上限只停该题，按已完成收尾、不熔断整轮。
     */
    static MemberResultPolicy.Outcome classify(JSONObject jo) {
        if (jo == null) {
            return MemberResultPolicy.Outcome.UNKNOWN;
        }
        // ServerGuard 本地冷却回放：没有真正打到服务端，不得当成一次新的失败去累计熔断
        if (jo.optBoolean("serverGuardReplay", false)) {
            return MemberResultPolicy.Outcome.ALREADY_DONE;
        }
        // 已答过 / 重复答题：按已完成收尾，不熔断整轮
        if (jo.optString("memo", "").contains("已答") || jo.optString("desc", "").contains("已答")) {
            return MemberResultPolicy.Outcome.ALREADY_DONE;
        }
        MemberResultPolicy.Outcome shared = MemberResultPolicy.classify(jo);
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

    /** 业务等待：先走统一节拍，再补足更大间隔；已熔断时立即返回。 */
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
