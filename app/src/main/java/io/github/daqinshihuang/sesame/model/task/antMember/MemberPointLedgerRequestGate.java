package io.github.daqinshihuang.sesame.model.task.antMember;

import org.json.JSONObject;

/**
 * 会员积分流水同步（{@code MemberPointLedger}）统一请求闸门。
 *
 * <p>积分流水与余额同步此前在 {@code syncBalance} / {@code fetchDirection} 直连
 * {@code ApplicationHook.requestString}：一次同步最多 2 + 24×2 = 50 次请求，
 * 探活每次触发都无预算、无节拍、无连续失败熔断。
 *
 * <p>本闸门按天保留状态（跨调用、跨天自动重置）：
 * <ul>
 *   <li>每日预算：占用共享会员每日预算的 {@code point.ledger} 分类（默认 80）；</li>
 *   <li>节拍：最小间隔 300ms + 150ms 稳定抖动；</li>
 *   <li>循环守卫：单日 80 次请求上限、同 key 尝试上限 2（每页一次，避免重复打）；</li>
 *   <li>熔断：连续 3 次失败、风控 / 繁忙 / 上限类按共享 {@link MemberResultPolicy} 驱动。</li>
 * </ul>
 */
public final class MemberPointLedgerRequestGate {

    /** 单日最多请求次数（2 次查询 + 最多 48 页流水 + 余量）。 */
    private static final int MAX_DAY_REQUESTS = 80;
    /** 最小请求间隔（毫秒）。 */
    private static final long MIN_INTERVAL_MS = 300L;
    /** 抖动幅度（毫秒）：稳定伪随机，避免机械固定节奏。 */
    private static final long JITTER_MS = 150L;
    /** 连续失败熔断阈值。 */
    private static final int MAX_CONSECUTIVE_FAILURES = 3;
    /** 同 key 尝试上限（每页一次，最多 2 次）。 */
    private static final int DEFAULT_MAX_ATTEMPTS_PER_KEY = 2;

    private static final MemberRequestGate GATE = new MemberRequestGate(
            "memberPointLedger",
            new MemberActionPacer(MAX_DAY_REQUESTS, MIN_INTERVAL_MS, JITTER_MS, MAX_CONSECUTIVE_FAILURES),
            new MemberLoopGuard(MAX_DAY_REQUESTS, 8, DEFAULT_MAX_ATTEMPTS_PER_KEY,
                    MAX_CONSECUTIVE_FAILURES, 3),
            BaseAntMember::consumeBudget);

    private MemberPointLedgerRequestGate() {
    }

    /** 每次同步入口调用：跨天时重置当日计数与熔断状态。 */
    public static void beginDay() {
        GATE.beginDayIfNeeded();
    }

    /** 当前是否已熔断。 */
    public static boolean isStopped() {
        return GATE.isStopped();
    }

    /** 请求前门控：未熔断 + 同 key 尝试未超上限 + 积分流水每日预算未超限。 */
    public static boolean allow(String key, int maxAttempts) {
        if (GATE.isStopped()) {
            return false;
        }
        return GATE.tryRequest(key, Math.max(1, maxAttempts))
                && GATE.consumeBudget(MemberActionBudget.CAT_POINT_LEDGER);
    }

    /** 登记一次响应对象（按共享策略分级驱动熔断）。 */
    public static void record(JSONObject jo) {
        GATE.record(jo);
    }

    /** 登记一次请求/解析异常：按可重试登记，连续异常同样熔断。 */
    public static void recordFailure() {
        GATE.record(MemberResultPolicy.Outcome.RETRYABLE);
    }

    /** 请求后节拍等待（熔断后不再等待）。 */
    public static void sleep() {
        GATE.sleep();
    }

    /** 熔断原因摘要（日志用）。 */
    public static String stopDetail() {
        return GATE.pacerStopReason() + "/" + GATE.guardStopReason();
    }
}
