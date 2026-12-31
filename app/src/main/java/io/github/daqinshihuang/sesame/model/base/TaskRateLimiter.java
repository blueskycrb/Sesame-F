package io.github.daqinshihuang.sesame.model.base;

import java.util.concurrent.ConcurrentHashMap;

import io.github.daqinshihuang.sesame.data.PerformanceMode;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 公共节流器：把各模块散落的固定 {@code TimeUtil.sleep(固定值)} 收敛为
 * 「最小间隔 + 失败指数退避」两件事，既能在空闲时免去无谓等待、又能在失败/风控时自动降速。
 *
 * <p>语义：
 * <ul>
 *   <li>{@link #await(String, long)}：距上一次同 key 调用至少间隔 {@code minIntervalMs} 才返回；
 *       首次调用不等待。等价于「若已空闲够久则直接放行，否则补足到最小间隔」——只快不慢。</li>
 *   <li>{@link #reportFailure(String, long)}：失败后把该 key 的最小间隔翻倍（上限 60s），
 *       避免对失败/风控接口保持原节奏空撞；下一次 {@code await} 生效。</li>
 *   <li>{@link #reportSuccess(String)}：成功后复位退避，恢复基础最小间隔。</li>
 *   <li>{@link #awaitIfBackoff(String)}：只在失败退避态下补足间隔（上限 15s），正常态零等待。</li>
 *   <li>{@link #reportModuleRisk(String, long)}：命中风控(1009)后给**整个模块**降速，
 *       该模块所有 {@code "模块.*"} 键的 await 自动按模块间隔生效，5 分钟后自然过期。</li>
 * </ul>
 *
 * <p>key 约定：{@code "模块.接口"}，如 {@code "AntOrchard.spreadManure"}。状态为进程内内存态，
 * 不落盘；跨天/模块停止可用 {@link #reset(String)} 清空。
 */
public class TaskRateLimiter {

    private static final long DEFAULT_MIN_INTERVAL_MS = 1000L;
    private static final long MAX_INTERVAL_MS = 60_000L;
    /**
     * RPC 桥统一退避的上限：比模块自身 60s 的上限短得多。
     * <p>桥上的退避是按接口名记的，一次网络抖动会把该接口接下来几次调用一起拖慢；
     * 15s 足够避开限流窗口，又不至于让用户感觉「卡住不动」。
     */
    private static final long MAX_RPC_BACKOFF_MS = 15_000L;

    /** key -> 上一次放行时刻（毫秒） */
    private static final ConcurrentHashMap<String, Long> LAST_CALL = new ConcurrentHashMap<>();

    /** key -> 当前生效的最小间隔（失败退避后增大；无退避时为 null，取调用方传入的 base） */
    private static final ConcurrentHashMap<String, Long> BACKOFF_INTERVAL = new ConcurrentHashMap<>();

    /**
     * 模块级降速：模块 TAG -> 生效间隔与截止时刻。
     * <p>命中风控(1009)时用，作用范围是该模块所有 {@code "模块.接口"} 键；
     * 与键级退避取最大值，不覆盖更保守的那一个。
     */
    private static final ConcurrentHashMap<String, ModuleBackoff> MODULE_BACKOFF =
            new ConcurrentHashMap<>();

    /** 模块级降速的默认有效期：与 TaskCommon 的风控冷却同一量级，过期后自动恢复原节奏 */
    private static final long MODULE_BACKOFF_WINDOW_MS = 5 * 60_000L;

    private static final class ModuleBackoff {
        final long intervalMs;
        final long untilMs;

        ModuleBackoff(long intervalMs, long untilMs) {
            this.intervalMs = intervalMs;
            this.untilMs = untilMs;
        }
    }

    private TaskRateLimiter() {
    }

    /**
     * 保证两次同 key 调用之间的最小间隔。空闲时间已超过间隔则立即返回（只快不慢）。
     *
     * @param key           节流键；为空直接返回
     * @param minIntervalMs 基础最小间隔（毫秒）；非正数按默认 1000ms 处理
     */
    public static void await(String key, long minIntervalMs) {
        if (PerformanceMode.isCooldownOff() || key == null || key.isEmpty()) {
            return;
        }
        long base = minIntervalMs > 0 ? minIntervalMs : DEFAULT_MIN_INTERVAL_MS;
        long now = System.currentTimeMillis();
        long effective = effectiveInterval(key, base, now);
        Long last = LAST_CALL.get(key);
        if (last != null) {
            long wait = last + effective - now;
            if (wait > 0) {
                TimeUtil.sleep(Math.min(wait, MAX_INTERVAL_MS));
            }
        }
        LAST_CALL.put(key, System.currentTimeMillis());
    }

    /** 该 key 当前是否处于失败退避态（可供 UI/日志观察）。 */
    public static boolean hasBackoff(String key) {
        return key != null && BACKOFF_INTERVAL.containsKey(key);
    }

    /**
     * 仅当该 key 处于退避态时才补足间隔；正常态立即返回，零等待。
     * <p>给 RPC 桥统一入口用：正常请求完全不受影响，只有失败过的接口才降速。
     */
    public static void awaitIfBackoff(String key) {
        if (PerformanceMode.isCooldownOff() || key == null || key.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        Long backoff = BACKOFF_INTERVAL.get(key);
        long module = moduleInterval(key, now);
        long effective = Math.max(backoff == null ? 0L : backoff, module);
        if (effective <= 0L) {
            return;
        }
        Long last = LAST_CALL.get(key);
        if (last != null) {
            long wait = last + Math.min(effective, MAX_RPC_BACKOFF_MS) - now;
            if (wait > 0) {
                TimeUtil.sleep(wait);
            }
        }
        LAST_CALL.put(key, System.currentTimeMillis());
    }

    /** 成功后复位该 key 的退避，恢复调用方传入的基础最小间隔。 */
    public static void reportSuccess(String key) {
        if (key != null) {
            BACKOFF_INTERVAL.remove(key);
        }
    }

    /**
     * 失败后指数退避：该 key 的最小间隔翻倍（首次失败即为基础间隔的 2 倍），上限 60s。
     *
     * @param key           节流键
     * @param baseIntervalMs 调用方的基础最小间隔（与 {@link #await} 传入值一致），非正数按默认处理
     */
    public static void reportFailure(String key, long baseIntervalMs) {
        if (key == null || key.isEmpty()) {
            return;
        }
        long base = baseIntervalMs > 0 ? baseIntervalMs : DEFAULT_MIN_INTERVAL_MS;
        BACKOFF_INTERVAL.merge(key, Math.min(base * 2, MAX_INTERVAL_MS),
                (old, v) -> Math.min(Math.max(old, 1L) * 2, MAX_INTERVAL_MS));
    }

    /** 清空指定 key 的节流状态（跨天重置或模块停止时调用）。 */
    public static void reset(String key) {
        if (key == null) {
            return;
        }
        LAST_CALL.remove(key);
        BACKOFF_INTERVAL.remove(key);
    }

    /**
     * 模块命中风控(1009)后的整体降速：该模块所有 {@code "模块.接口"} 键的 await
     * 至少等待 {@code baseIntervalMs} 的 2 倍，重复命中继续翻倍（上限 60s），5 分钟后过期。
     *
     * @param moduleTag     模块 TAG（与节流键的 {@code "模块."} 前缀一致），如 {@code AntFarm}
     * @param baseIntervalMs 该模块的基础最小间隔；非正数按默认 1000ms 处理
     */
    public static void reportModuleRisk(String moduleTag, long baseIntervalMs) {
        if (moduleTag == null || moduleTag.isEmpty()) {
            return;
        }
        long base = baseIntervalMs > 0 ? baseIntervalMs : DEFAULT_MIN_INTERVAL_MS;
        long now = System.currentTimeMillis();
        MODULE_BACKOFF.compute(moduleTag, (tag, old) -> {
            long next = old == null || old.untilMs <= now
                    ? Math.min(base * 2, MAX_INTERVAL_MS)
                    : Math.min(Math.max(old.intervalMs, 1L) * 2, MAX_INTERVAL_MS);
            return new ModuleBackoff(next, now + MODULE_BACKOFF_WINDOW_MS);
        });
    }

    /** 该模块当前是否处于风控降速期（供日志/界面观察）。 */
    public static boolean hasModuleBackoff(String moduleTag) {
        if (moduleTag == null || moduleTag.isEmpty()) {
            return false;
        }
        ModuleBackoff backoff = MODULE_BACKOFF.get(moduleTag);
        return backoff != null && backoff.untilMs > System.currentTimeMillis();
    }

    /** 键级退避与模块级降速取最大值；模块级已过期的不参与。 */
    private static long effectiveInterval(String key, long base, long now) {
        long keyInterval = BACKOFF_INTERVAL.getOrDefault(key, base);
        long module = moduleInterval(key, now);
        return Math.min(Math.max(keyInterval, module), MAX_INTERVAL_MS);
    }

    /** 找出作用在当前键上的模块级间隔（{@code key} 以 {@code "模块Tag."} 开头）。 */
    static long moduleInterval(String key, long now) {
        long interval = 0L;
        for (java.util.Map.Entry<String, ModuleBackoff> entry : MODULE_BACKOFF.entrySet()) {
            ModuleBackoff backoff = entry.getValue();
            if (backoff.untilMs <= now) {
                continue;
            }
            if (key.startsWith(entry.getKey() + ".") && backoff.intervalMs > interval) {
                interval = backoff.intervalMs;
            }
        }
        return interval;
    }

    /** 单测清场：清掉键级、模块级与上次放行时刻，避免用例互相影响。 */
    static void resetStateForTest() {
        LAST_CALL.clear();
        BACKOFF_INTERVAL.clear();
        MODULE_BACKOFF.clear();
    }
}
