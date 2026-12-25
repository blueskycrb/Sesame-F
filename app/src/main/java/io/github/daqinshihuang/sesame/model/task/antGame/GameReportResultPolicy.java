package io.github.daqinshihuang.sesame.model.task.antGame;

import org.json.JSONObject;

import java.util.Locale;

/**
 * 游戏上报结果分级策略。
 *
 * <p>现状问题（antGame/ 模块）：
 * <ul>
 *   <li>{@code GameTask.login} / {@code executeSingleReport} 只判断
 *       {@code resJson.optInt("code") == 1}：HTTP 401/403、429、5xx、风控页、
 *       非 JSON 错误页全部落入「业务失败」同一分支，既不区分是否该重登、是否该退避，
 *       也无法决定要不要记录下来给上层熔断；</li>
 *   <li>{@code login} 的失败日志把 HTTP 状态码当成业务 code 打印
 *       （{@code "登录接口⚠️报错(Code" + respCode + ")"}），排查时误以为业务返回了该码；</li>
 *   <li>业务失败一律清空 {@code cachedToken}，包括风控/限流/服务端 5xx，
 *       导致下一次又要重新登录，反而放大外部请求量；</li>
 *   <li>{@code GameSpecPlayer} 完全丢弃响应体，只看 {@code code == 1}，
 *       无法区分 token 失效 / 风控 / 限流以做退避。</li>
 * </ul>
 *
 * <p>本类给出统一分级 {@link Outcome}、是否清 token、是否值得重试、以及按分级计算的
 * 指数退避时长（纯函数，不依赖系统时钟）。纯逻辑类，无 Android / Xposed 依赖。
 */
public final class GameReportResultPolicy {

    /** 上报/登录结果分级。 */
    public enum Outcome {
        /** 游戏服返回 code=1（业务成功）。 */
        SUCCESS,
        /** 授权/登录态失效：HTTP 401/403 或响应提示 token 失效。 */
        TOKEN_INVALID,
        /** 限流/操作过快：HTTP 429 或提示「频繁」。 */
        RATE_LIMITED,
        /** 风控/安全验证：验证码、风险拦截页。 */
        RISK_CONTROL,
        /** 服务端 5xx：可退避重试。 */
        SERVER_BUSY,
        /** 请求非法：HTTP 400/404/405。 */
        INVALID_REQUEST,
        /** 网络/超时/IO 异常（由调用方 catch 后显式返回）。 */
        NETWORK,
        /** 其余未知失败。 */
        UNKNOWN
    }

    private GameReportResultPolicy() {
    }

    /**
     * 按 HTTP 状态 + 响应体分级。
     *
     * @param httpCode      HTTP 状态码；0 表示未拿到状态（如连接异常）
     * @param responseBody  响应体（可为 null / 非 JSON）
     */
    public static Outcome classify(int httpCode, String responseBody) {
        if (httpCode == 401 || httpCode == 403) {
            return Outcome.TOKEN_INVALID;
        }
        if (httpCode == 429) {
            return Outcome.RATE_LIMITED;
        }
        if (httpCode >= 500 && httpCode <= 599) {
            return Outcome.SERVER_BUSY;
        }
        if (httpCode == 400 || httpCode == 404 || httpCode == 405) {
            return Outcome.INVALID_REQUEST;
        }
        return classifyBody(responseBody);
    }

    /** 仅按响应体分级（用于 HTTP 200 或未拿到状态码的场景）。 */
    public static Outcome classifyBody(String responseBody) {
        String body = responseBody == null ? "" : responseBody.trim();
        if (body.isEmpty()) {
            return Outcome.UNKNOWN;
        }
        // 1. 标准 JSON 成功响应优先判定：{"code":1,...} / {"success":true}
        if (body.startsWith("{")) {
            try {
                JSONObject jo = new JSONObject(body);
                if (jo.has("code") && jo.optInt("code", Integer.MIN_VALUE) == 1) {
                    return Outcome.SUCCESS;
                }
                if (jo.optBoolean("success", false)) {
                    return Outcome.SUCCESS;
                }
            } catch (Throwable ignored) {
                // 非完整 JSON，继续走关键词判定
            }
        }
        String lower = body.toLowerCase(Locale.ROOT);
        // 2. 风控 / 安全验证
        if (body.contains("风控") || body.contains("安全验证") || body.contains("验证码")
                || lower.contains("captcha") || lower.contains("risk_control")
                || lower.contains("riskcontrol") || lower.contains("security check")) {
            return Outcome.RISK_CONTROL;
        }
        // 3. 限流 / 操作频繁
        if (body.contains("频繁") || body.contains("操作过快")
                || lower.contains("too many") || lower.contains("rate limit")
                || lower.contains("ratelimit") || lower.contains("toomanyrequests")) {
            return Outcome.RATE_LIMITED;
        }
        // 4. 登录态 / token 失效
        if (lower.contains("unauthorized") || lower.contains("invalid token")
                || lower.contains("token expired") || lower.contains("token invalid")
                || body.contains("登录失效") || body.contains("未登录") || body.contains("授权失效")) {
            return Outcome.TOKEN_INVALID;
        }
        return Outcome.UNKNOWN;
    }

    /** 是否成功。 */
    public static boolean isSuccess(Outcome outcome) {
        return outcome == Outcome.SUCCESS;
    }

    /** 失败时是否需要清空本地缓存的 token（只有登录态失效才清）。 */
    public static boolean shouldClearToken(Outcome outcome) {
        return outcome == Outcome.TOKEN_INVALID;
    }

    /** 是否值得退避后重试（服务端繁忙 / 网络 / 限流）。 */
    public static boolean retryable(Outcome outcome) {
        return outcome == Outcome.SERVER_BUSY || outcome == Outcome.NETWORK
                || outcome == Outcome.RATE_LIMITED;
    }

    /**
     * 指数退避时长（毫秒），按 attempt 递增并封顶；不可重试的分级返回 0。
     *
     * @param outcome 结果分级
     * @param attempt 第几次失败（从 0 开始）
     */
    public static long backoffMs(Outcome outcome, int attempt) {
        if (outcome == null || attempt < 0) {
            return 0L;
        }
        long base;
        long cap;
        switch (outcome) {
            case SERVER_BUSY:
                base = 800L;
                cap = 8_000L;
                break;
            case NETWORK:
                base = 1_000L;
                cap = 10_000L;
                break;
            case RATE_LIMITED:
                base = 1_500L;
                cap = 30_000L;
                break;
            case UNKNOWN:
                base = 600L;
                cap = 4_000L;
                break;
            default:
                return 0L;
        }
        int shift = Math.min(attempt, 5);
        return Math.min(cap, base * (1L << shift));
    }
}
