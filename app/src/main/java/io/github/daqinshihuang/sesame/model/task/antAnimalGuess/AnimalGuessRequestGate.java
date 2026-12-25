package io.github.daqinshihuang.sesame.model.task.antAnimalGuess;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionPacer;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberLoopGuard;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberRequestGate;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 天天动物猜（动物运动会）统一请求闸门。
 *
 * <p>此前动物猜通过 {@code AnimalSportsRpc} 直连 7 个接口，只有调用点的 {@code TimeUtil.sleep(400)}：
 * 没有每日上限、没有单轮请求预算、没有连续失败/风控熔断，活动结束后仍按原节奏空打。
 *
 * <p>本闸门把整包 RPC 统一纳入：每日预算（{@code sports.other} 分类，落盘
 * {@code animalguess_daily_budget.json}）、最小间隔节拍、单轮请求上限、同 key 尝试上限、
 * 连续失败熔断与结果分级。
 */
public final class AnimalGuessRequestGate {

    /** 单轮最多请求次数（配置、积分、期号、下注、任务列表与领奖）。 */
    private static final int MAX_ROUND_REQUESTS = 40;
    /** 最小请求间隔（毫秒）：下注链路偏慢，避免与活动服务端节奏冲突。 */
    private static final long MIN_INTERVAL_MS = 800L;
    /** 抖动幅度（毫秒）：稳定伪随机，避免机械固定节奏。 */
    private static final long JITTER_MS = 200L;
    /** 连续失败熔断阈值。 */
    private static final int MAX_CONSECUTIVE_FAILURES = 3;
    /** 同 key 单轮最多尝试次数。 */
    private static final int MAX_ATTEMPTS_PER_KEY = 6;

    private static final MemberRequestGate GATE = new MemberRequestGate(
            "animalGuess",
            new MemberActionPacer(MAX_ROUND_REQUESTS, MIN_INTERVAL_MS, JITTER_MS, MAX_CONSECUTIVE_FAILURES),
            new MemberLoopGuard(MAX_ROUND_REQUESTS, 12, MAX_ATTEMPTS_PER_KEY, MAX_CONSECUTIVE_FAILURES, 3),
            AnimalGuessBudget::consume);

    private AnimalGuessRequestGate() {
    }

    /** 每轮开头调用：重置节拍与守卫，并校验业务日预算。 */
    public static void beginRound() {
        GATE.beginRound();
        AnimalGuessBudget.roll();
    }

    /** 当前是否已熔断（风控 / 上限 / 连续失败 / 单轮预算耗尽）。 */
    public static boolean isStopped() {
        return GATE.isStopped();
    }

    /** 请求前门控：未熔断 + 同 key 本轮尝试未超上限 + 每日预算未超限。 */
    public static boolean allow(String key) {
        return !GATE.isStopped()
                && GATE.tryRequest(key, MAX_ATTEMPTS_PER_KEY)
                && GATE.consumeBudget(MemberActionBudget.CAT_SPORTS_OTHER);
    }

    /** 登记一次响应文本：按 JSON 分级驱动熔断；空响应按可重试。 */
    public static void record(String raw) {
        GATE.recordText(raw);
    }

    /** 登记一次请求异常（网络 / 超时 / 解析失败等）。 */
    public static void recordFailure() {
        GATE.record(MemberResultPolicy.Outcome.RETRYABLE);
    }

    /** 等待到下一次可请求（统一节拍）；已熔断时不等待。 */
    public static void sleep() {
        GATE.sleep();
    }

    /** 兼容原固定等待：先走统一节拍，再补足配置的更长间隔；熔断后立即返回。 */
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

    /** 熔断原因（日志用）。 */
    public static String stopDetail() {
        return GATE.pacerStopReason() + "/" + GATE.guardStopReason();
    }
}
