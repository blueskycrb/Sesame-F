package io.github.daqinshihuang.sesame.model.task.antDodo;

import org.json.JSONObject;

/**
 * 神奇物种 RPC 结果分级：把「成功 / 幂等已完成 / 配额已满 / 风控 / 繁忙 / 可重试 / 未知」
 * 从散落的 {@code checkResultCode} + 文案判断里收敛到一处。
 *
 * <p>现状问题（AntDodo.java）：
 * <ul>
 *   <li>抽卡/帮抽/赠卡/道具循环里只判 {@code checkResultCode}：失败后循环继续打（如
 *       {@code collectAnimalCard} 的 {@code for (j < leftFreeQuota)} 不 break），
 *       遇到 1009 风控或 102 繁忙时整轮持续 hammer；</li>
 *   <li>{@code isTransientSystemError} 只看 {@code SYSTEM_ERROR + retryable}，
 *       其它网络超时/并发拦截没有统一分级；</li>
 *   <li>「已领取/已抽完/无法重复领取」等幂等应答被当一般失败，日志刷错且下一轮重复请求。</li>
 * </ul>
 *
 * <p>本类只做纯规则判定，不读网络/状态。调用方按 {@link #isSuccessLike} 判成功、
 * 按 {@link #shouldStopRound} 立即熔断、按 {@link #canRetry} 决定退避重试。
 *
 * <p>纯逻辑类，无 Android / Xposed 依赖。
 */
public final class DodoResultPolicy {

    private DodoResultPolicy() {
    }

    public enum Outcome {
        /** 明确成功。 */
        SUCCESS,
        /** 服务端表示「已领取 / 已抽完 / 无法重复领取」等幂等已完成：按成功收尾。 */
        ALREADY_DONE,
        /** 今日抽卡/帮抽/赠卡次数已满等配额类结果：本轮该类动作停止。 */
        QUOTA_FULL,
        /** 风控/验证拦截（1009、验证后继续、人气太旺）。 */
        RISK_CONTROL,
        /** 服务端繁忙（102、服务器开小差）：本轮不再继续打。 */
        SERVER_BUSY,
        /** 瞬时失败（网络/超时/并发/SYSTEM_ERROR）：可在预算内退避重试。 */
        RETRYABLE,
        /** 未知/其他失败：停当前项，不轻易停整轮。 */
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
                jo.optString("errorMessage", ""), jo.optString("errorTip", ""), jo.optString("desc", ""));
        Outcome byText = classify(code, desc);
        if (byText != Outcome.UNKNOWN) {
            return byText;
        }
        // 某些接口只回 success=true 不带 resultCode
        if (jo.optBoolean("success", false)) {
            return Outcome.SUCCESS;
        }
        return byText;
    }

    /** 结果码 + 文案分级。所有入参可空。 */
    public static Outcome classify(String resultCode, String resultDesc) {
        String code = resultCode == null ? "" : resultCode.trim();
        String desc = resultDesc == null ? "" : resultDesc;

        // 风控最优先：即使文案带其他词也不能当普通失败继续打
        if ("1009".equals(code) || desc.contains("验证后继续") || desc.contains("人气太旺")) {
            return Outcome.RISK_CONTROL;
        }
        if ("SUCCESS".equalsIgnoreCase(code) || "200".equals(code) || "100".equals(code)) {
            return Outcome.SUCCESS;
        }
        // 幂等已完成：按成功收尾，不再重试
        if ("ALREADY_DONE".equals(code)
                || desc.contains("已领取") || desc.contains("已完结")
                || desc.contains("无法重复领取") || desc.contains("重复领取")
                || desc.contains("已经领取") || desc.contains("已领完")
                || desc.contains("已抽完") || desc.contains("已经抽完")
                || desc.contains("已收集") || desc.contains("已经收集")) {
            return Outcome.ALREADY_DONE;
        }
        // 配额已满 / 次数用完
        if ("QUOTA_FULL".equals(code) || "LIMIT_EXCEEDED".equals(code)
                || desc.contains("已达上限") || desc.contains("次数已满") || desc.contains("今日已满")
                || desc.contains("到达上限") || desc.contains("已达今日上限") || desc.contains("超过上限")
                || desc.contains("次数已用完") || desc.contains("次数用完") || desc.contains("今日次数已用完")
                || desc.contains("抽卡次数已用完") || desc.contains("今日抽卡次数已用完")) {
            return Outcome.QUOTA_FULL;
        }
        // 服务端繁忙
        if ("102".equals(code) || desc.contains("服务器正在开小差") || desc.contains("系统繁忙")
                || desc.contains("服务繁忙")) {
            return Outcome.SERVER_BUSY;
        }
        // 可重试的瞬时失败
        if ("SYSTEM_ERROR".equals(code) || "BUSINESS_CONCURRENCE_INTERCEPT".equals(code)
                || "BUSSINESS_CONCURRENCE_INTERCEPT".equals(code) || "TIMEOUT".equals(code)
                || "NETWORK_ERROR".equals(code) || "500".equals(code) || "502".equals(code)
                || "503".equals(code) || "504".equals(code)
                || desc.contains("网络") || desc.contains("超时") || desc.contains("系统异常")
                || desc.toLowerCase(java.util.Locale.ROOT).contains("timeout")
                || desc.contains("并发") || desc.contains("稍后再试") || desc.contains("稍后重试")) {
            return Outcome.RETRYABLE;
        }
        return Outcome.UNKNOWN;
    }

    /**
     * 兼容旧 {@code isTransientSystemError} 语义：服务端明确回 SYSTEM_ERROR 且 retryable=true。
     */
    public static boolean isTransientSystemError(JSONObject jo) {
        return jo != null
                && !jo.optBoolean("success", false)
                && "SYSTEM_ERROR".equals(jo.optString("resultCode", "").trim())
                && jo.optBoolean("retryable", false);
    }

    /** 是否按成功处理：成功与幂等已完成都算（记成功、不重试）。 */
    public static boolean isSuccessLike(Outcome o) {
        return o == Outcome.SUCCESS || o == Outcome.ALREADY_DONE;
    }

    /** 是否停止当前项：除可重试外都停（未知也停，避免对未知错误反复 hammer）。 */
    public static boolean shouldBreakItem(Outcome o) {
        return o != null && o != Outcome.RETRYABLE;
    }

    /** 是否整轮停止：风控、繁忙、配额已满都立即停。 */
    public static boolean shouldStopRound(Outcome o) {
        return o == Outcome.RISK_CONTROL || o == Outcome.SERVER_BUSY || o == Outcome.QUOTA_FULL;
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
                return v;
            }
        }
        return "";
    }
}
