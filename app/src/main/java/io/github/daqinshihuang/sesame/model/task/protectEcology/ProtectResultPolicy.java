package io.github.daqinshihuang.sesame.model.task.protectEcology;

import org.json.JSONObject;

/**
 * 保护生态 RPC 结果分级：把「成功 / 幂等已完成 / 每日上限 / 能量不足 / 风控 / 繁忙 / 可重试 / 未知」
 * 从散落的文字判断里收敛到一处。
 *
 * <p>现状问题（ProtectEcology.java）：
 * <ul>
 *   <li>{@code exchangeTree()} 先看 {@code checkResultCode} 再看 {@code getJSONObject("userCertificate")}：
 *       服务端已保护成功，但回包缺字段/解析异常时被 catch 成 {@code false}，
 *       调用方据此 {@code break} 且不记次数——一次成功的保护被当成失败，后续项目也停住；</li>
 *   <li>{@code protectReserve()} 的 {@code while (Status.canExchangeReserveToday(...))} 只依赖本地计数，
 *       服务端回「已保护/已达上限」时照样反复请求；</li>
 *   <li>遇到 1009 风控或 102 繁忙，各子任务各自 {@code break} 后继续下一个子任务，整轮持续 hammer。</li>
 * </ul>
 *
 * <p>本类只做纯规则判定，不读网络/状态。调用方按 {@link #isSuccessLike} 决定「算成功并记配额」、
 * 按 {@link #shouldBreakItem} 决定「停止当前项目」、按 {@link #shouldStopRound} 决定「整轮熔断」。
 *
 * <p>纯逻辑类，无 Android / Xposed 依赖。
 */
public final class ProtectResultPolicy {

    private ProtectResultPolicy() {
    }

    public enum Outcome {
        /** 明确成功。 */
        SUCCESS,
        /** 服务端表示「已保护 / 已领取 / 已点亮」等幂等已完成：按成功收尾，不重复尝试。 */
        ALREADY_DONE,
        /** 每日次数上限（已达上限 / 次数已满）。 */
        QUOTA_FULL,
        /** 能量不足。 */
        ENERGY_LACK,
        /** 风控/验证拦截（1009、验证后继续、人气太旺）。 */
        RISK_CONTROL,
        /** 服务端繁忙（102、服务器开小差）：本轮不再继续打。 */
        SERVER_BUSY,
        /** 瞬时失败（网络/超时/并发拦截）：可在预算内重试。 */
        RETRYABLE,
        /** 未知/其他失败：停当前项目，不轻易停整轮。 */
        UNKNOWN
    }

    /** 默认重试基础间隔：5 秒。 */
    public static final long BASE_RETRY_DELAY_MS = 5_000L;
    /** 重试间隔封顶：60 秒。 */
    public static final long MAX_RETRY_DELAY_MS = 60_000L;

    /** 从 JSON 回包提取常见字段后分级。 */
    public static Outcome classify(JSONObject jo) {
        if (jo == null) {
            return Outcome.UNKNOWN;
        }
        String code = firstNonEmpty(jo.optString("resultCode", ""), jo.optString("code", ""),
                jo.optString("error", ""), jo.optString("errorCode", ""));
        String desc = firstNonEmpty(jo.optString("resultDesc", ""), jo.optString("memo", ""),
                jo.optString("errorMessage", ""), jo.optString("errorTip", ""));
        return classify(code, desc);
    }

    /** 结果码 + 文案分级。所有入参可空。 */
    public static Outcome classify(String resultCode, String resultDesc) {
        String code = resultCode == null ? "" : resultCode.trim();
        String desc = resultDesc == null ? "" : resultDesc;

        // 风控最优先：即使文案里带其他词也不能当普通失败继续打
        if ("1009".equals(code) || desc.contains("验证后继续") || desc.contains("人气太旺")) {
            return Outcome.RISK_CONTROL;
        }
        if ("SUCCESS".equalsIgnoreCase(code) || "200".equals(code)) {
            return Outcome.SUCCESS;
        }
        // 幂等已完成：按成功收尾
        if ("ALREADY_DONE".equals(code) || desc.contains("已保护") || desc.contains("已领取")
                || desc.contains("已完结") || desc.contains("无法重复领取") || desc.contains("重复领取")
                || desc.contains("已经领取") || desc.contains("已兑换") || desc.contains("已点亮")
                || desc.contains("已经点亮")) {
            return Outcome.ALREADY_DONE;
        }
        // 每日上限
        if (desc.contains("已达上限") || desc.contains("次数已满") || desc.contains("今日已满")
                || desc.contains("到达上限") || desc.contains("已达今日上限") || desc.contains("超过上限")) {
            return Outcome.QUOTA_FULL;
        }
        // 能量不足
        if ("ENERGY_LACK".equals(code) || desc.contains("能量不足") || desc.contains("能量不够")) {
            return Outcome.ENERGY_LACK;
        }
        // 服务端繁忙
        if ("102".equals(code) || desc.contains("服务器正在开小差") || desc.contains("系统繁忙")
                || desc.contains("服务繁忙")) {
            return Outcome.SERVER_BUSY;
        }
        // 可重试的瞬时失败
        if ("BUSINESS_CONCURRENCE_INTERCEPT".equals(code) || "BUSSINESS_CONCURRENCE_INTERCEPT".equals(code)
                || "TIMEOUT".equals(code) || "NETWORK_ERROR".equals(code)
                || "500".equals(code) || "502".equals(code) || "503".equals(code) || "504".equals(code)
                || desc.contains("网络") || desc.contains("超时")
                || desc.toLowerCase(java.util.Locale.ROOT).contains("timeout")
                || desc.contains("并发") || desc.contains("稍后再试") || desc.contains("稍后重试")) {
            return Outcome.RETRYABLE;
        }
        return Outcome.UNKNOWN;
    }

    /** 是否按成功处理：成功与幂等已完成都算（应记配额/不再重试）。 */
    public static boolean isSuccessLike(Outcome o) {
        return o == Outcome.SUCCESS || o == Outcome.ALREADY_DONE;
    }

    /** 是否停止当前项目：除可重试外都停（未知也停，避免对未知错误反复 hammer）。 */
    public static boolean shouldBreakItem(Outcome o) {
        return o != null && o != Outcome.RETRYABLE;
    }

    /** 是否整轮停止：风控与繁忙立即停，其他留给连续失败熔断处理。 */
    public static boolean shouldStopRound(Outcome o) {
        return o == Outcome.RISK_CONTROL || o == Outcome.SERVER_BUSY;
    }

    /** 是否可在预算内重试。 */
    public static boolean canRetry(Outcome o) {
        return o == Outcome.RETRYABLE;
    }

    /** 第 attempt 次重试前的等待：5s → 10s → 20s → 40s，封顶 60s。 */
    public static long retryDelayMillis(int attempt) {
        if (attempt <= 0) {
            return 0L;
        }
        int shift = Math.min(attempt - 1, 4);
        long d = BASE_RETRY_DELAY_MS << shift;
        return Math.min(d, MAX_RETRY_DELAY_MS);
    }

    private static String firstNonEmpty(String... values) {
        for (String v : values) {
            if (v != null && !v.trim().isEmpty()) {
                return v.trim();
            }
        }
        return "";
    }
}
