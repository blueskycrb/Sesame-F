package io.github.daqinshihuang.sesame.model.task.antStall;

import org.json.JSONObject;

import java.util.Locale;

/**
 * 蚂蚁新村 RPC 结果分级：把「成功 / 幂等已完成 / 次数上限 / 风控 / 繁忙 / 可重试 / 终态 /
 * 未注册 / 不支持 RPC / 未知」从散落的 {@code checkResultCode} + 中文文案判断里收敛到一处。
 *
 * <p>现状问题（AntStall.java）：
 * <ul>
 *   <li>{@code collectManure()} 用 {@code errorMessage.equals("系统繁忙，请稍后再试。")}
 *       精确匹配中文，命中后直接写 {@code stall::queryManureInfo} 当日标记——
 *       一次临时繁忙被升级成「今天都不再收肥料」；</li>
 *   <li>{@code taskList()} 同样用 errorMessage 精确匹配「系统繁忙」，命中就写
 *       {@code antstall::blockTask}，而 {@code AntStallRpcCall.taskList()} 读到该标记直接
 *       返回 null：一轮临时繁忙导致整天任务列表都拉不到（连次日黑名单同步也被跳过）；</li>
 *   <li>{@code assistFriend()} 直接用 {@code jo.getString("code")} 判断 600000027，
 *       回包没有 code 字段时抛 JSONException，被外层 catch 吞掉后整轮助力直接结束；</li>
 *   <li>{@code throwManure()} 用 {@code resultCode.equals("B_OVER_LIMIT_COUNT_OF_THROW_FROM")}
 *       单点判断，{@code friendHomeOpenShop()} 用字符串比对 1004 提前退出，判据各不相同。</li>
 * </ul>
 *
 * <p>本类只做纯规则判定，不读网络/状态。调用方按 {@link #isSuccessLike(Outcome)} 判成功、
 * 按 {@link #shouldStopLoop(Outcome)} 立即熔断循环、按 {@link #shouldStopDay(Outcome)}
 * 决定是否写当日标记、按 {@link #canRetry(Outcome)} 判断是否可退避重试。
 *
 * <p>纯逻辑类，无 Android / Xposed 依赖。
 */
public final class StallResultPolicy {

    private StallResultPolicy() {
    }

    public enum Outcome {
        /** 明确成功。 */
        SUCCESS,
        /** 幂等已完成（已领取/已签到/已营业/已收摊/无法重复领取等）：按成功收尾，不重试。 */
        ALREADY_DONE,
        /** 次数达到上限（助力/被助力/邀请/丢肥料上限等）：本轮该类动作停止，当日不再试。 */
        QUOTA_LIMIT,
        /** 风控/验证拦截（1009、验证后继续、人气太旺等）：立即停止本轮。 */
        RISK_CONTROL,
        /** 服务端繁忙（102、系统繁忙、开小差等）：本轮不再继续打，但不下整日封禁。 */
        SERVER_BUSY,
        /** 瞬时失败（3000、网络、超时、并发、retryable 等）：可在预算内退避重试。 */
        RETRYABLE,
        /** 终态失败（1004 请求不合法、人传人关系不存在/非法用户等）：不要重复请求。 */
        TERMINAL,
        /** 好友未注册新村（userStatus=UNREGISTER）：跳过该好友，不算失败。 */
        UNREGISTERED,
        /** 接口不支持 RPC（400000040）：交给 TaskAlternative 伪申报。 */
        UNSUPPORTED,
        /** 未知/其他失败：停当前项，不轻易停整轮。 */
        UNKNOWN
    }

    /** 重试基础间隔：2 秒。 */
    public static final long BASE_RETRY_DELAY_MS = 2_000L;
    /** 重试间隔封顶：30 秒。 */
    public static final long MAX_RETRY_DELAY_MS = 30_000L;

    /**
     * 按业务码识别「今日次数上限」类返回码（人传人助力/邀请链路）。
     * 服务端返回的 code 可能是数字字符串，也可能放在 resultCode/errorCode 里。
     */
    public static boolean isAssistLimitCode(String code) {
        String c = code == null ? "" : code.trim();
        return "600000027".equals(c)   // 今日助力他人次数上限
                || "600000028".equals(c) // 被助力次数上限
                || "600000029".equals(c) // 一对一接受邀请达到限制
                || "600000031".equals(c); // 人传人完成邀请过于频繁
    }

    /** 从 JSON 回包提取常见字段后分级。 */
    public static Outcome classify(JSONObject jo) {
        if (jo == null) {
            return Outcome.UNKNOWN;
        }
        // 好友未注册：friend.home 的常态返回，不是失败
        if ("UNREGISTER".equals(jo.optString("userStatus", "").trim())) {
            return Outcome.UNREGISTERED;
        }
        String code = codeOf(jo);
        String desc = descOf(jo);
        Outcome byText = classify(code, desc);
        if (byText == Outcome.SUCCESS) {
            return byText;
        }
        // 业务判定优先级：风控/上限/繁忙/幂等/不支持/终态 > success 布尔 > 可重试
        if (byText == Outcome.QUOTA_LIMIT || byText == Outcome.RISK_CONTROL
                || byText == Outcome.SERVER_BUSY || byText == Outcome.ALREADY_DONE
                || byText == Outcome.UNSUPPORTED || byText == Outcome.TERMINAL) {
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
        String lower = desc.toLowerCase(Locale.ROOT);

        // 风控最优先：命中即停，不能被普通失败文案掩盖
        if ("1009".equals(code) || desc.contains("验证后继续") || desc.contains("人气太旺")
                || desc.contains("风控") || desc.contains("风险操作")
                || desc.contains("操作频繁") || desc.contains("操作过于频繁")) {
            return Outcome.RISK_CONTROL;
        }
        // 接口不支持 RPC：由 TaskAlternative 处理，不当作失败重试
        if ("400000040".equals(code) || desc.contains("不支持rpc") || desc.contains("不支持RPC")
                || desc.contains("rpc调用")) {
            return Outcome.UNSUPPORTED;
        }
        if ("1004".equals(code)) {
            return Outcome.TERMINAL;
        }
        if ("600000010".equals(code) || "600000015".equals(code)) {
            // 人传人邀请关系不存在 / 完成邀请非法用户：对当前好友为终态
            return Outcome.TERMINAL;
        }
        // 今日/本账号次数上限
        if (isAssistLimitCode(code) || "B_OVER_LIMIT_COUNT_OF_THROW_FROM".equals(code)
                || "QUOTA_FULL".equals(code) || "LIMIT_EXCEEDED".equals(code)
                || desc.contains("上限") || desc.contains("次数用完") || desc.contains("次数已用完")
                || desc.contains("次数不足") || desc.contains("今日已满") || desc.contains("已达今日")) {
            return Outcome.QUOTA_LIMIT;
        }
        // 服务端繁忙：临时性，下轮可重试，不应写当日标记
        if ("102".equals(code) || desc.contains("系统繁忙") || desc.contains("服务繁忙")
                || desc.contains("服务器正在开小差") || desc.contains("服务器开小差")) {
            return Outcome.SERVER_BUSY;
        }
        // 幂等已完成：按成功收尾，不再重试
        if ("ALREADY_DONE".equals(code) || "DUPLICATE".equals(code)
                || "B_USER_SHOP_OPENING".equals(code) || "B_NOT_OPEN_SHOP".equals(code)
                || desc.contains("已领取") || desc.contains("已经领取") || desc.contains("已领完")
                || desc.contains("已签到") || desc.contains("无法重复领取") || desc.contains("重复领取")
                || desc.contains("已在营业") || desc.contains("已不在营业")
                || desc.contains("已完成") || desc.contains("无需重复")) {
            return Outcome.ALREADY_DONE;
        }
        if ("SUCCESS".equalsIgnoreCase(code) || "200".equals(code) || "100".equals(code)) {
            return Outcome.SUCCESS;
        }
        // 可重试的瞬时失败
        if ("SYSTEM_ERROR".equals(code) || "TIMEOUT".equals(code) || "NETWORK_ERROR".equals(code)
                || "BUSINESS_CONCURRENCE_INTERCEPT".equals(code)
                || "BUSSINESS_CONCURRENCE_INTERCEPT".equals(code)
                || "REMOTE_INVOKE_EXCEPTION".equals(code) || "3000".equals(code)
                || "500".equals(code) || "502".equals(code) || "503".equals(code) || "504".equals(code)
                || desc.contains("网络") || desc.contains("超时") || desc.contains("系统异常")
                || desc.contains("并发") || desc.contains("稍后再试") || desc.contains("稍后重试")
                || desc.contains("请稍后") || lower.contains("timeout")) {
            return Outcome.RETRYABLE;
        }
        return Outcome.UNKNOWN;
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

    /** 是否应写「当日不再尝试」标记：只有上限类才整天停，繁忙/瞬时失败不下。 */
    public static boolean shouldStopDay(Outcome outcome) {
        return outcome == Outcome.QUOTA_LIMIT;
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
        return firstNonEmpty(jo.optString("resultDesc", ""), jo.optString("desc", ""),
                jo.optString("memo", ""), jo.optString("resultMsg", ""),
                jo.optString("errorMsg", ""), jo.optString("errorMessage", ""),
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
