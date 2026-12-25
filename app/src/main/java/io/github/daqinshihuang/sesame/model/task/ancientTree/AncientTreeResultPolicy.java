package io.github.daqinshihuang.sesame.model.task.ancientTree;

import org.json.JSONObject;

/**
 * 古树保护 RPC 结果分级：把「成功 / 幂等已完成 / 次数上限 / 能量不足 / 风控 / 繁忙 / 可重试 /
 * 终态 / 未知」从散落的 {@code MessageUtil.checkResultCode} 布尔判断里收敛到一处。
 *
 * <p>现状问题（AncientTree.java）：
 * <ul>
 *   <li>首页、区县、项目详情与保护四处都只调 {@code checkResultCode}，失败一律当普通失败，
 *       分不清「古树已保护 / 今日次数达上限 / 能量不足」与「风控 1009 / 繁忙 102」；</li>
 *   <li>区县循环里 {@code currentEnergy < protectExpense} 直接 {@code break} 只停当前区县，
 *       但服务端返回「已达上限 / 能量不足」时仍可能继续查下一个项目；</li>
 *   <li>风控与繁忙没有单独口径，整轮会继续沿城市/区县/古树三层循环请求。</li>
 * </ul>
 *
 * <p>本类只做纯规则判定，不读网络/状态。调用方按 {@link #isSuccessLike} 决定「算成功并记配额」、
 * 按 {@link #shouldStopRound} 决定「整轮熔断」、按 {@link #canRetry} 决定「可在预算内重试」。
 *
 * <p>纯逻辑类，无 Android / Xposed 依赖。
 */
public final class AncientTreeResultPolicy {

    private AncientTreeResultPolicy() {
    }

    public enum Outcome {
        /** 明确成功。 */
        SUCCESS,
        /** 服务端表示「已保护 / 已领取 / 已完成」等幂等已完成：按成功收尾，不重复尝试。 */
        ALREADY_DONE,
        /** 每日次数上限（已达上限 / 次数已满 / 今日已满）。 */
        QUOTA_FULL,
        /** 能量不足。 */
        ENERGY_LACK,
        /** 风控 / 验证拦截（1009、验证后继续、人气太旺、操作频繁）。 */
        RISK_CONTROL,
        /** 服务端繁忙（102、系统繁忙、开小差）。 */
        SERVER_BUSY,
        /** 瞬时失败（网络 / 超时 / 并发拦截）：可在预算内重试。 */
        RETRYABLE,
        /** 终态失败（参数非法 / 活动结束 / 不存在 / 未开通 / 不支持 RPC）。 */
        TERMINAL,
        /** 未知 / 其他失败。 */
        UNKNOWN
    }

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
        String lowerDesc = desc.toLowerCase(java.util.Locale.ROOT);

        // 风控最优先：即使文案里带其他词也不能当普通失败继续打
        if ("1009".equals(code) || desc.contains("验证后继续") || desc.contains("人气太旺")
                || desc.contains("风控") || desc.contains("风险操作")
                || desc.contains("操作频繁") || desc.contains("安全验证")) {
            return Outcome.RISK_CONTROL;
        }
        // 不支持 RPC / 参数非法 / 活动结束：终态
        if ("400000040".equals(code) || "1004".equals(code) || "INVALID_PARAM".equals(code)
                || "PARAM_ERROR".equals(code) || "CLOSED".equals(code) || "OFFLINE".equals(code)
                || desc.contains("不支持rpc") || desc.contains("不支持RPC")
                || desc.contains("参数非法") || desc.contains("参数错误")
                || desc.contains("活动结束") || desc.contains("活动已结束")
                || desc.contains("不存在") || desc.contains("未开通") || desc.contains("已下架")) {
            return Outcome.TERMINAL;
        }
        if ("SUCCESS".equalsIgnoreCase(code) || "200".equals(code) || "100".equals(code)) {
            return Outcome.SUCCESS;
        }
        // 幂等已完成：按成功收尾
        if ("ALREADY_DONE".equals(code) || desc.contains("已保护") || desc.contains("已领取")
                || desc.contains("已完成") || desc.contains("已结束")
                || desc.contains("无法重复领取") || desc.contains("重复领取")
                || desc.contains("已点亮") || desc.contains("已经领取")) {
            return Outcome.ALREADY_DONE;
        }
        // 每日上限
        if (desc.contains("已达上限") || desc.contains("次数已满") || desc.contains("今日已满")
                || desc.contains("到达上限") || desc.contains("已达今日上限")
                || desc.contains("超过上限") || desc.contains("次数已用完")
                || desc.contains("每日上限")) {
            return Outcome.QUOTA_FULL;
        }
        // 能量不足
        if ("ENERGY_LACK".equals(code) || desc.contains("能量不足") || desc.contains("能量不够")) {
            return Outcome.ENERGY_LACK;
        }
        // 服务端繁忙
        if ("102".equals(code) || desc.contains("系统繁忙") || desc.contains("服务繁忙")
                || desc.contains("服务器正在开小差") || desc.contains("服务器开小差")
                || desc.contains("系统拥挤") || desc.contains("开小差")) {
            return Outcome.SERVER_BUSY;
        }
        // 可重试的瞬时失败
        if ("BUSINESS_CONCURRENCE_INTERCEPT".equals(code) || "BUSSINESS_CONCURRENCE_INTERCEPT".equals(code)
                || "TIMEOUT".equals(code) || "NETWORK_ERROR".equals(code)
                || "SYSTEM_ERROR".equals(code) || "3000".equals(code)
                || "500".equals(code) || "502".equals(code) || "503".equals(code) || "504".equals(code)
                || desc.contains("网络") || desc.contains("超时") || lowerDesc.contains("timeout")
                || desc.contains("并发") || desc.contains("稍后再试") || desc.contains("稍后重试")
                || desc.contains("请稍后")) {
            return Outcome.RETRYABLE;
        }
        return Outcome.UNKNOWN;
    }

    /** 是否按成功处理：成功与幂等已完成都算（应记配额 / 不再重试）。 */
    public static boolean isSuccessLike(Outcome o) {
        return o == Outcome.SUCCESS || o == Outcome.ALREADY_DONE;
    }

    /** 是否整轮停止：风控与繁忙立即停。 */
    public static boolean shouldStopRound(Outcome o) {
        return o == Outcome.RISK_CONTROL || o == Outcome.SERVER_BUSY || o == Outcome.TERMINAL;
    }

    /** 是否可在预算内重试。 */
    public static boolean canRetry(Outcome o) {
        return o == Outcome.RETRYABLE;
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
