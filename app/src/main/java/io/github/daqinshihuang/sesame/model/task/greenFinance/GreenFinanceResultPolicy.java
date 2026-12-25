package io.github.daqinshihuang.sesame.model.task.greenFinance;

import org.json.JSONObject;

import java.util.Locale;

/**
 * 绿色经营（greenFinance）RPC 结果分级：把「成功 / 幂等已完成 / 次数上限 / 风控 / 繁忙 /
 * 可重试 / 终态 / 不支持 / 未知」从散落的 {@code optBoolean("success")} 与字符串比较
 * 收敛到一处。
 *
 * <p>现状问题（greenFinance/ 模块）：
 * <ul>
 *   <li>{@code GreenFinance.java} 全文 0 处 {@code checkSuccess / checkResultCode}，
 *       全部用 {@code jo.optBoolean("success")} 判断；签到场景、5 类行为打卡、捐助、
 *       好友金币巡查、推广任务都只分「成功 / 失败」；</li>
 *   <li>签到的「[20000701]规则检查失败」是场景级终态，之前只能靠一段文案 contains 特判；
 *       其余终态（未开通 / 参数非法 / 已结束）每轮重复请求；</li>
 *   <li>上限（600000027/28/29/31、今日已领、次数上限）与繁忙（102 / 系统繁忙）混在
 *       {@code success=false} 里：好友金币巡查遇到任一失败直接 break，既不区分能否重试，
 *       也不在风控时停轮；</li>
 *   <li>风控（1009 / 人气太旺 / 验证后继续）从未上报 {@code TaskCommon.noteRiskControl}；</li>
 *   <li>{@code submitTick} 需同时看 {@code success=true} 与 {@code result.result=true}，
 *       缺少后者时会被误当成功继续；{@code BasePromoTaskRpcCall.doTask} 只记录失败
 *       后继续打下一个 trigger，遇到 1009 仍不停。</li>
 * </ul>
 *
 * <p>本类只做纯规则判定，不读网络/状态。调用方按 {@link #isSuccessLike(Outcome)} 判成功、
 * 按 {@link #shouldStopLoop(Outcome)} 停止本轮后续动作、按 {@link #shouldStopDay(Outcome)}
 * 决定是否写当日标记、按 {@link #canRetry(Outcome)} 判断是否可退避重试。
 *
 * <p>纯逻辑类，无 Android / Xposed 依赖。
 */
public final class GreenFinanceResultPolicy {

    private GreenFinanceResultPolicy() {
    }

    public enum Outcome {
        /** 明确成功。 */
        SUCCESS,
        /** 幂等已完成（已签到 / 已打卡 / 已领取 / 今日已捐完）：按成功收尾，不重试。 */
        ALREADY_DONE,
        /** 次数/额度/资源上限（600000027/28/29/31、今日上限、次数已满、已领完）：当日不再试。 */
        QUOTA_LIMIT,
        /** 风控/验证拦截（1009、人气太旺、验证后继续、操作频繁）：立即停轮并当日停。 */
        RISK_CONTROL,
        /** 服务端繁忙（102、系统繁忙、开小差）：本轮不再继续打，但不下整日封禁。 */
        SERVER_BUSY,
        /** 瞬时失败（3000、网络、超时、并发等）：可在预算内退避重试。 */
        RETRYABLE,
        /** 终态失败（1004、参数非法、未开通、活动结束、规则检查失败）：不要重复请求。 */
        TERMINAL,
        /** 接口不支持 RPC（400000040 / 不支持rpc / XRiverNotFound）：交给 TaskAlternative。 */
        UNSUPPORTED,
        /** 未知/其他业务失败：停当前项，不轻易停整轮。 */
        UNKNOWN
    }

    /** 重试基础间隔：2 秒。 */
    public static final long BASE_RETRY_DELAY_MS = 2_000L;
    /** 重试间隔封顶：30 秒。 */
    public static final long MAX_RETRY_DELAY_MS = 30_000L;

    /** 从 JSON 回包提取常见字段后分级。 */
    public static Outcome classify(JSONObject jo) {
        if (jo == null) {
            return Outcome.UNKNOWN;
        }
        String code = codeOf(jo);
        String desc = descOf(jo);
        Outcome byText = classify(code, desc);
        if (byText == Outcome.QUOTA_LIMIT || byText == Outcome.RISK_CONTROL
                || byText == Outcome.SERVER_BUSY || byText == Outcome.ALREADY_DONE
                || byText == Outcome.UNSUPPORTED || byText == Outcome.TERMINAL) {
            return byText;
        }
        if (isOkLike(jo) && !isNestedFalse(jo)) {
            return Outcome.SUCCESS;
        }
        if (jo.optBoolean("retryable", false) || jo.optBoolean("retriable", false)) {
            return Outcome.RETRYABLE;
        }
        return byText;
    }

    /**
     * 绿色经营侧成功判定：success=true / isSuccess=true，
     * 或 resultCode=100/SUCCESS，或 code=100000000。
     */
    public static boolean isOkLike(JSONObject jo) {
        if (jo == null) {
            return false;
        }
        if (jo.optBoolean("success", false) || jo.optBoolean("isSuccess", false)) {
            return true;
        }
        String resultCode = jo.optString("resultCode", "");
        if ("100".equals(resultCode) || "SUCCESS".equalsIgnoreCase(resultCode)) {
            return true;
        }
        return "100000000".equals(jo.optString("code", ""));
    }

    /**
     * {@code submitTick} 之类回包 {@code success=true} 但 {@code result.result=false}：
     * 表示业务动作未生效，不能算成功。
     */
    public static boolean isNestedFalse(JSONObject jo) {
        if (jo == null) {
            return false;
        }
        Object r = jo.opt("result");
        return r instanceof Boolean && !((Boolean) r);
    }

    /** 结果码 + 文案分级。所有入参可空。 */
    public static Outcome classify(String resultCode, String resultDesc) {
        String code = resultCode == null ? "" : resultCode.trim();
        String desc = resultDesc == null ? "" : resultDesc;
        String lower = desc.toLowerCase(Locale.ROOT);

        // 风控最优先：命中即停，不能被普通失败文案掩盖
        if ("1009".equals(code) || desc.contains("验证后继续")
                || desc.contains("人气太旺") || desc.contains("风控")
                || desc.contains("风险操作") || desc.contains("操作频繁")
                || desc.contains("操作过于频繁") || desc.contains("安全验证")
                || desc.contains("账号异常")) {
            return Outcome.RISK_CONTROL;
        }
        // 接口不支持 RPC：交给 TaskAlternative，不当作普通失败
        if ("400000040".equals(code) || desc.contains("不支持rpc") || desc.contains("不支持RPC")
                || desc.contains("XRiverNotFound") || desc.contains("rpc调用")) {
            return Outcome.UNSUPPORTED;
        }
        // 未开通 / 参数非法 / 不存在 / 已结束 / 规则检查失败：终态，不重试
        if ("1004".equals(code) || "INVALID_PARAM".equals(code) || "PARAM_ERROR".equals(code)
                || "UNREGISTER".equals(code) || "UNREGISTERED".equals(code)
                || "CLOSED".equals(code) || "OFFLINE".equals(code)
                || desc.contains("参数非法") || desc.contains("参数错误")
                || desc.contains("未开通") || desc.contains("未注册")
                || desc.contains("已下架") || desc.contains("活动结束")
                || desc.contains("活动已结束") || desc.contains("不存在")
                || desc.contains("规则检查") || desc.contains("规则校验")) {
            return Outcome.TERMINAL;
        }
        // 次数 / 额度 / 资源上限
        if ("600000027".equals(code) || "600000028".equals(code)
                || "600000029".equals(code) || "600000031".equals(code)
                || "QUOTA_FULL".equals(code) || "LIMIT_EXCEEDED".equals(code)
                || "NO_QUOTA".equals(code) || code.startsWith("B_OVER_LIMIT")
                || desc.startsWith("B_OVER_LIMIT")
                || desc.contains("次数上限") || desc.contains("次数用完") || desc.contains("次数已用完")
                || desc.contains("次数已满")
                || desc.contains("次数不足") || desc.contains("今日已满") || desc.contains("已达今日")
                || desc.contains("已达上限") || desc.contains("每日上限") || desc.contains("今日上限")
                || desc.contains("已领完") || desc.contains("已抢光") || desc.contains("已抢完")
                || desc.contains("已售罄") || desc.contains("库存不足") || desc.contains("超过上限")
                || desc.contains("已达到上限") || desc.contains("领取上限") || desc.contains("已达最大")
                || desc.contains("未中奖") || desc.contains("今日已领")
                || desc.contains("已捐完") || desc.contains("今日已捐完")
                || desc.contains("金币不足") || desc.contains("已达捐赠上限")) {
            return Outcome.QUOTA_LIMIT;
        }
        // 服务端繁忙：临时性，下轮可重试，不应写当日标记
        if ("102".equals(code) || "BUSY".equals(code) || "SYSTEM_BUSY".equals(code)
                || desc.contains("系统繁忙") || desc.contains("服务繁忙")
                || desc.contains("服务器正在开小差") || desc.contains("服务器开小差")
                || desc.contains("系统拥挤") || desc.contains("开小差")) {
            return Outcome.SERVER_BUSY;
        }
        // 幂等已完成：按成功收尾，不再重试
        if ("ALREADY_DONE".equals(code) || "DUPLICATE".equals(code)
                || "HAS_RECEIVED".equals(code) || "RECEIVED".equals(code)
                || "B_HAS_RECEIVED".equals(code)
                || desc.contains("已签到") || desc.contains("已领取") || desc.contains("已经领取")
                || desc.contains("已兑换") || desc.contains("已参与") || desc.contains("已收")
                || desc.contains("已打卡") || desc.contains("今日已打卡")
                || desc.contains("已捐助") || desc.contains("已捐赠")
                || desc.contains("已收集") || desc.contains("已领过")
                || desc.contains("无法重复领取") || desc.contains("重复领取")
                || desc.contains("已完成") || desc.contains("无需重复")
                || desc.contains("已签过") || desc.contains("已经签到")) {
            return Outcome.ALREADY_DONE;
        }
        if ("SUCCESS".equalsIgnoreCase(code) || "200".equals(code) || "100".equals(code)
                || "100000000".equals(code)) {
            return Outcome.SUCCESS;
        }
        // 可重试的瞬时失败
        if ("SYSTEM_ERROR".equals(code) || "TIMEOUT".equals(code) || "NETWORK_ERROR".equals(code)
                || "BUSINESS_CONCURRENCE_INTERCEPT".equals(code)
                || "BUSSINESS_CONCURRENCE_INTERCEPT".equals(code)
                || "REMOTE_INVOKE_EXCEPTION".equals(code) || "3000".equals(code)
                || "500".equals(code) || "502".equals(code) || "503".equals(code) || "504".equals(code)
                || desc.contains("网络") || desc.contains("超时") || desc.contains("系统异常")
                || desc.contains("系统出错") || desc.contains("并发") || desc.contains("稍后再试")
                || desc.contains("稍后重试") || desc.contains("请稍后")
                || lower.contains("timeout")) {
            return Outcome.RETRYABLE;
        }
        return Outcome.UNKNOWN;
    }

    /** 是否幂等已完成（已签到 / 已打卡 / 已领取 / 已捐助）。 */
    public static boolean isAlreadyDone(JSONObject jo) {
        return classify(jo) == Outcome.ALREADY_DONE;
    }

    /** 是否风控。 */
    public static boolean isRisk(JSONObject jo) {
        return classify(jo) == Outcome.RISK_CONTROL;
    }

    /** 成功或幂等已完成，均应视为「已收口」。 */
    public static boolean isSuccessLike(Outcome outcome) {
        return outcome == Outcome.SUCCESS || outcome == Outcome.ALREADY_DONE;
    }

    /** 命中即应停止本轮该类动作：上限 / 风控 / 繁忙 / 终态 / 不支持。 */
    public static boolean shouldStopLoop(Outcome outcome) {
        return outcome == Outcome.QUOTA_LIMIT || outcome == Outcome.RISK_CONTROL
                || outcome == Outcome.SERVER_BUSY || outcome == Outcome.TERMINAL
                || outcome == Outcome.UNSUPPORTED;
    }

    /**
     * 是否应写「当日不再尝试」标记：上限类整天停；绿色经营的 1009 风控会拦截同一账号
     * 当天其它请求，也整天停（写模块级风控标记，而不是把业务项标记成已完成）。
     */
    public static boolean shouldStopDay(Outcome outcome) {
        return outcome == Outcome.QUOTA_LIMIT || outcome == Outcome.RISK_CONTROL;
    }

    /** 是否可在预算内退避重试。 */
    public static boolean canRetry(Outcome outcome) {
        return outcome == Outcome.RETRYABLE;
    }

    /** 第 attempt 次失败后的退避毫秒数（指数退避，封顶 {@link #MAX_RETRY_DELAY_MS}）。 */
    public static long retryDelayMs(int attempt) {
        int n = Math.max(1, attempt);
        long d = BASE_RETRY_DELAY_MS;
        for (int i = 1; i < n && d < MAX_RETRY_DELAY_MS; i++) {
            d *= 2;
        }
        return Math.min(d, MAX_RETRY_DELAY_MS);
    }

    /** 签到场景的「规则检查失败」终态（[20000701]）。 */
    public static boolean isRuleCheckFailed(JSONObject jo) {
        return jo != null && descOf(jo).contains("规则检查");
    }

    /** 提取业务码：依次尝试 resultCode / code / errorCode / error / errorTip。 */
    public static String codeOf(JSONObject jo) {
        if (jo == null) {
            return "";
        }
        return firstNonEmpty(jo.optString("resultCode", ""), jo.optString("code", ""),
                jo.optString("errorCode", ""), jo.optString("error", ""),
                jo.optString("errorTip", ""));
    }

    /** 提取业务文案：依次尝试常见描述字段。 */
    public static String descOf(JSONObject jo) {
        if (jo == null) {
            return "";
        }
        return firstNonEmpty(jo.optString("desc", ""), jo.optString("resultDesc", ""),
                jo.optString("errorMessage", ""), jo.optString("memo", ""),
                jo.optString("resultMsg", ""), jo.optString("errorMsg", ""),
                jo.optString("errorTip", ""), jo.optString("resultView", ""));
    }

    private static String firstNonEmpty(String... values) {
        if (values == null) {
            return "";
        }
        for (String v : values) {
            if (v != null && !v.trim().isEmpty()) {
                return v.trim();
            }
        }
        return "";
    }
}
