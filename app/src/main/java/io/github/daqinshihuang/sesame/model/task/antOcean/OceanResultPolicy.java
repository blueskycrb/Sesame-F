package io.github.daqinshihuang.sesame.model.task.antOcean;

import org.json.JSONObject;

import java.util.Locale;

/**
 * 神奇海洋 RPC 结果分级：把「成功 / 幂等已完成 / 次数上限 / 风控 / 繁忙 / 可重试 / 未知」
 * 从散落的 {@code checkResultCode} + 中文文案判断里收敛到一处。
 *
 * <p>现状问题（AntOcean.java）：
 * <ul>
 *   <li>{@code cleanFriendOcean()} 用 {@code if (jo.has("resultDesc"))} 一刀切：
 *       任何带 resultDesc 的响应都直接 return false，只有 {@code resultDesc.contains("上限")}
 *       才会打标记，文案换英文或换说法就漏判；幂等「已清理」被当失败；</li>
 *   <li>{@code cleanOcean(userId, rubbishNumber)} 根本不看失败，循环照样按 rubbishNumber 重打；</li>
 *   <li>{@code antfishReceiveTaskAward()} 用 {@code !success} + 文案记录「今天不再执行」，
 *       但同时把标记写到了错误的 key（{@code ANTAIFISH_TaskAward_Limitid}）；</li>
 *   <li>各循环没有「风控/繁忙/上限立即停本轮」的统一判据。</li>
 * </ul>
 *
 * <p>本类只做纯规则判定，不读网络/状态。调用方按 {@link #isSuccessLike(Outcome)} 判成功、
 * 按 {@link #shouldStopLoop(Outcome)} 立即熔断、按 {@link #canRetry(Outcome)} 决定是否可退避重试。
 *
 * <p>纯逻辑类，无 Android / Xposed 依赖。
 */
public final class OceanResultPolicy {

    private OceanResultPolicy() {
    }

    public enum Outcome {
        /** 明确成功。 */
        SUCCESS,
        /** 幂等已完成（已领取/已清理/无法重复领取等）：按成功收尾，不重试。 */
        ALREADY_DONE,
        /** 次数/清理上限已到：本轮该类动作停止。 */
        QUOTA_LIMIT,
        /** 风控/验证拦截（1009、600000027、验证后继续等）：立即停止本轮该类动作。 */
        RISK_CONTROL,
        /** 服务端繁忙（102、系统开小差）：本轮不再继续打。 */
        SERVER_BUSY,
        /** 瞬时失败（网络/超时/并发/SYSTEM_ERROR/retryable）：可在预算内退避重试。 */
        RETRYABLE,
        /** 未知/其他失败：停当前项，不轻易停整轮。 */
        UNKNOWN
    }

    /** 重试基础间隔：5 秒。 */
    public static final long BASE_RETRY_DELAY_MS = 5_000L;
    /** 重试间隔封顶：60 秒。 */
    public static final long MAX_RETRY_DELAY_MS = 60_000L;

    /** 从 JSON 回包提取常见字段后分级。 */
    public static Outcome classify(JSONObject jo) {
        if (jo == null) {
            return Outcome.UNKNOWN;
        }
        String code = firstNonEmpty(jo.optString("resultCode", ""), jo.optString("code", ""),
                jo.optString("errorCode", ""), jo.optString("error", ""));
        String desc = firstNonEmpty(jo.optString("resultDesc", ""), jo.optString("desc", ""),
                jo.optString("memo", ""), jo.optString("resultMsg", ""), jo.optString("errorMsg", ""),
                jo.optString("errorMessage", ""), jo.optString("errorTip", ""));
        Outcome byText = classify(code, desc);
        if (byText == Outcome.SUCCESS || byText == Outcome.ALREADY_DONE
                || byText == Outcome.QUOTA_LIMIT || byText == Outcome.RISK_CONTROL
                || byText == Outcome.SERVER_BUSY) {
            return byText;
        }
        if (jo.optBoolean("success", false) || jo.optBoolean("isSuccess", false)) {
            return Outcome.SUCCESS;
        }
        if (jo.optBoolean("retryable", false) || jo.optBoolean("retriable", false)) {
            return Outcome.RETRYABLE;
        }
        return byText;
    }

    /** 结果码 + 文案分级。所有入参可空。 */
    public static Outcome classify(String resultCode, String resultDesc) {
        String code = resultCode == null ? "" : resultCode.trim();
        String desc = resultDesc == null ? "" : resultDesc;

        // 风控最优先：命中即停，不能被普通失败文案掩盖
        if ("1009".equals(code) || "600000027".equals(code)
                || desc.contains("验证后继续") || desc.contains("人气太旺")
                || desc.contains("风控") || desc.contains("风险操作")
                || desc.contains("操作频繁") || desc.contains("操作过于频繁")) {
            return Outcome.RISK_CONTROL;
        }
        if ("SUCCESS".equalsIgnoreCase(code) || "200".equals(code) || "100".equals(code)) {
            return Outcome.SUCCESS;
        }
        // 幂等已完成：按成功收尾，不再重试
        if ("ALREADY_DONE".equals(code) || "DUPLICATE".equals(code)
                || desc.contains("已领取") || desc.contains("已经领取") || desc.contains("已领完")
                || desc.contains("已清理") || desc.contains("已经清理") || desc.contains("已回收")
                || desc.contains("已完成") || desc.contains("无法重复领取") || desc.contains("重复领取")
                || desc.contains("无需重复") || desc.contains("已评价") || desc.contains("已经评价")) {
            return Outcome.ALREADY_DONE;
        }
        // 次数/清理上限
        if ("QUOTA_FULL".equals(code) || "LIMIT_EXCEEDED".equals(code)
                || desc.contains("上限") || desc.contains("次数用完") || desc.contains("次数已用完")
                || desc.contains("次数不足") || desc.contains("今日已满") || desc.contains("已达今日")
                || desc.contains("无法再")) {
            return Outcome.QUOTA_LIMIT;
        }
        // 服务端繁忙
        if ("102".equals(code) || desc.contains("系统繁忙") || desc.contains("服务繁忙")
                || desc.contains("服务器正在开小差") || desc.contains("服务器开小差")) {
            return Outcome.SERVER_BUSY;
        }
        // 可重试的瞬时失败
        if ("SYSTEM_ERROR".equals(code) || "TIMEOUT".equals(code) || "NETWORK_ERROR".equals(code)
                || "BUSINESS_CONCURRENCE_INTERCEPT".equals(code)
                || "BUSSINESS_CONCURRENCE_INTERCEPT".equals(code)
                || "REMOTE_INVOKE_EXCEPTION".equals(code) || "3000".equals(code)
                || "500".equals(code) || "502".equals(code) || "503".equals(code) || "504".equals(code)
                || desc.contains("网络") || desc.contains("超时") || desc.contains("系统异常")
                || desc.contains("并发") || desc.contains("稍后再试") || desc.contains("稍后重试")
                || desc.contains("请稍后") || desc.toLowerCase(Locale.ROOT).contains("timeout")) {
            return Outcome.RETRYABLE;
        }
        return Outcome.UNKNOWN;
    }

    /** 成功或幂等已完成，均应视为「已收口」。 */
    public static boolean isSuccessLike(Outcome outcome) {
        return outcome == Outcome.SUCCESS || outcome == Outcome.ALREADY_DONE;
    }

    /** 命中即应停止本轮该类动作：上限 / 风控 / 服务端繁忙。 */
    public static boolean shouldStopLoop(Outcome outcome) {
        return outcome == Outcome.QUOTA_LIMIT || outcome == Outcome.RISK_CONTROL
                || outcome == Outcome.SERVER_BUSY;
    }

    /** 是否可在预算内退避重试。 */
    public static boolean canRetry(Outcome outcome) {
        return outcome == Outcome.RETRYABLE;
    }

    /**
     * 兼容旧 {@code isTransientSystemError} 语义：服务端明确回 SYSTEM_ERROR 且 retryable=true。
     */
    public static boolean isTransientSystemError(JSONObject jo) {
        return jo != null && !jo.optBoolean("success", false)
                && "SYSTEM_ERROR".equals(jo.optString("resultCode"))
                && jo.optBoolean("retryable", false);
    }

    /**
     * 第 {@code attempt} 次重试前的指数退避（从 1 开始）：5s、10s、20s…封顶 60s。
     * 非法 attempt 按 1 处理。
     */
    public static long retryDelayMs(int attempt) {
        int n = Math.max(1, attempt);
        long delay = BASE_RETRY_DELAY_MS;
        for (int i = 1; i < n && delay < MAX_RETRY_DELAY_MS; i++) {
            delay = Math.min(MAX_RETRY_DELAY_MS, delay * 2L);
        }
        return Math.min(MAX_RETRY_DELAY_MS, delay);
    }

    private static String firstNonEmpty(String... values) {
        if (values == null) {
            return "";
        }
        for (String v : values) {
            if (v != null && !v.trim().isEmpty()) {
                return v;
            }
        }
        return "";
    }
}
