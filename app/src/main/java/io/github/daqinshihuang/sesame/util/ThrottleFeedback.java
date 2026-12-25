package io.github.daqinshihuang.sesame.util;

import io.github.daqinshihuang.sesame.model.base.TaskRateLimiter;

/**
 * RPC 失败退避联动：把「请求是否失败」「是否命中风控」两类信号接到公共节流器。
 *
 * <p>{@link TaskRateLimiter} 本来就有失败翻倍退避，但全仓库没有任何地方回报过结果，
 * 于是退避永远不生效、失败接口继续按原节奏空撞。这里补上这条信号链：
 * <ul>
 *   <li>桥层请求失败（异常或空响应）→ {@link #onRpcFailure(String)}；</li>
 *   <li>{@link ServerGuard} 的风控分类 → {@link #onRiskControl(String, ServerGuard.Kind)}。</li>
 * </ul>
 *
 * <p>成功复位只由风控分类的 NONE 分支负责，桥层不报成功：
 * 限流回包在桥层看是「有响应」，若那里复位，就会把刚记下的风控退避立刻抹掉。
 *
 * <p>key 统一用 {@code "rpc." + method}，与各模块手工 await 的「模块.接口」互不干扰。
 */
public final class ThrottleFeedback {

    /** 失败后的基础退避间隔；首次失败即为 2 倍，之后翻倍，桥层上限 15s。 */
    private static final long BASE_INTERVAL_MS = 1000L;

    private ThrottleFeedback() {
    }

    /** 构造节流键；method 为空时返回 null，调用方据此跳过。 */
    public static String keyOf(String method) {
        return method == null || method.isEmpty() ? null : "rpc." + method;
    }

    /** 请求发出前调用：只有该接口处于失败退避态时才等待，正常态零等待。 */
    public static void awaitBefore(String method) {
        String key = keyOf(method);
        if (key == null) {
            return;
        }
        try {
            TaskRateLimiter.awaitIfBackoff(key);
        } catch (Throwable ignored) {
            // 退避只是降速，任何异常都不能挡住真正的请求
        }
    }

    /** 请求失败（异常 / 空响应）回报：让该接口后续调用自动降速。 */
    public static void onRpcFailure(String method) {
        String key = keyOf(method);
        if (key == null) {
            return;
        }
        try {
            TaskRateLimiter.reportFailure(key, BASE_INTERVAL_MS);
        } catch (Throwable ignored) {
        }
    }

    /** 风控分类回报：NONE 视为接口恢复并复位退避；限流/验证/繁忙/网络异常触发退避。 */
    public static void onRiskControl(String method, ServerGuard.Kind kind) {
        String key = keyOf(method);
        if (key == null) {
            return;
        }
        try {
            if (kind == null || kind == ServerGuard.Kind.NONE) {
                TaskRateLimiter.reportSuccess(key);
            } else if (kind != ServerGuard.Kind.UNSUPPORTED) {
                // UNSUPPORTED 是宿主版本不支持该接口，等多久都不会变可用，退避只会白拖慢模块
                TaskRateLimiter.reportFailure(key, BASE_INTERVAL_MS);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 该接口当前是否处于退避态（供日志/界面观察）。 */
    public static boolean isBackingOff(String method) {
        String key = keyOf(method);
        return key != null && TaskRateLimiter.hasBackoff(key);
    }
}
