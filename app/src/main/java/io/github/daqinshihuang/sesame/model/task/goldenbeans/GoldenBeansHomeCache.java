package io.github.daqinshihuang.sesame.model.task.goldenbeans;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 金豆夺宝「轮内快照缓存」：把同一轮里重复拉取的主页 / 任务列表 / 乐园列表 / 商城 / 矿工页
 * 合并成一次请求。
 *
 * <p>现状问题（goldenbeans/ 模块）：
 * <ul>
 *   <li>{@code GoldenBeansTasks.processEntry()} 对每个入口各拉一次 {@code homeOf}；
 *       {@code GoldenBeansExchange.exchangeManure()} 又调 {@code home()}；
 *       {@code GoldenBeansExchange.exchangeSesame()} 又调 {@code homeOf(ALCHEMY)}；
 *       {@code GoldenBeansMall.jarCount()} 在每件勾选商品兑换前都调一次 {@code home()}：
 *       一轮最多 1 次（入口）+ 1 次（换豆）+ 5 次（商城金豆罐预检）主页请求；</li>
 *   <li>{@code GoldenBeansGameCenter.run()} 每轮循环顶部 {@code fetchGameList()}，
 *       抽奖/上报成功后再次 {@code fetchGameList()} 判断是否推进，随后 {@code continue}
 *       回到循环顶部又拉一次：每次动作多出 1 次完全重复的列表请求（最坏 64 轮）；</li>
 *   <li>{@code GoldenBeansMall.fetchItems()} 每轮无条件拉商城列表；
 *       {@code FLAG_CATALOGUE} 注释写着「候选同步的当日标记」，但从未被读取；</li>
 *   <li>{@code GoldenBeansMall.orderCount()} 每件商品兑换前后各拉一次订单列表。</li>
 * </ul>
 *
 * <p>用法：多个具名槽位各自 TTL（默认 30 秒），加载结果为空/异常不写缓存并返回 null；
 * 写操作（换豆、兑换、抽奖、领奖、签到）后按 key {@link #invalidate(String)}，
 * 跨轮在 {@code run()} 开头 {@link #invalidateAll()} 清空。
 *
 * <p>纯逻辑类，无 Android / Xposed 依赖，线程安全。
 */
public final class GoldenBeansHomeCache {

    /** 快照加载器：返回原始响应字符串。 */
    public interface Loader {
        String load();
    }

    /** 农场入口主页（bizType=MASTER）。 */
    public static final String KEY_HOME_FARM = "home:FARM";
    /** 炼金入口主页（bizType=ZHIMA）。 */
    public static final String KEY_HOME_ALCHEMY = "home:ALCHEMY";
    /** 农场入口任务列表。 */
    public static final String KEY_TASK_LIST_FARM = "taskList:FARM";
    /** 炼金入口任务列表。 */
    public static final String KEY_TASK_LIST_ALCHEMY = "taskList:ALCHEMY";
    /** 金豆乐园游戏与权益列表。 */
    public static final String KEY_GAME_LIST = "gameList";
    /** 金豆商城商品列表。 */
    public static final String KEY_MALL_ITEMS = "mallItems";
    /** 金豆罐余额（来自主页 jarInfo）。 */
    public static final String KEY_JAR_COUNT = "jarCount";
    /** 金猫矿工主页。 */
    public static final String KEY_MINER_HOME = "minerHome";

    /** 默认快照有效期：30 秒（够覆盖一轮各步骤，又不至于跨轮读到旧数据）。 */
    public static final long DEFAULT_TTL_MS = 30_000L;

    private static final class Entry {
        final String raw;
        final long at;

        Entry(String raw, long at) {
            this.raw = raw;
            this.at = at;
        }
    }

    private final long ttlMs;
    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private int hits;
    private int misses;
    private int failures;
    private int invalidations;

    public GoldenBeansHomeCache() {
        this(DEFAULT_TTL_MS);
    }

    public GoldenBeansHomeCache(long ttlMs) {
        this.ttlMs = Math.max(0L, ttlMs);
    }

    private static String norm(String key) {
        return key == null ? "" : key.trim();
    }

    /**
     * 取指定槽位快照：命中未过期缓存直接返回；否则调用 loader 重新加载。
     * 加载结果为空或异常返回 null（不写缓存），由调用方按「本轮不可用」处理。
     */
    public synchronized String get(String key, Loader loader, long nowMillis) {
        String k = norm(key);
        if (isValid(k, nowMillis)) {
            hits++;
            return entries.get(k).raw;
        }
        misses++;
        String raw = null;
        try {
            raw = loader == null ? null : loader.load();
        } catch (Throwable ignored) {
            raw = null;
        }
        if (raw == null || raw.trim().isEmpty()) {
            failures++;
            return null;
        }
        entries.put(k, new Entry(raw, nowMillis));
        return raw;
    }

    /** 槽位当前是否有效（存在且未过期）。 */
    public synchronized boolean isValid(String key, long nowMillis) {
        Entry e = entries.get(norm(key));
        return e != null && ttlMs > 0L && nowMillis - e.at < ttlMs;
    }

    /** 直接写入快照（已有响应可复用时）。空串/空白不写入。 */
    public synchronized void put(String key, String raw, long nowMillis) {
        if (raw == null || raw.trim().isEmpty()) {
            return;
        }
        entries.put(norm(key), new Entry(raw, nowMillis));
    }

    /** 失效单个槽位（写操作后调用）。 */
    public synchronized void invalidate(String key) {
        entries.remove(norm(key));
        invalidations++;
    }

    /** 清空全部槽位（跨轮开头调用）。 */
    public synchronized void invalidateAll() {
        entries.clear();
        invalidations++;
    }

    /** 只看当前缓存内容，不触发加载。 */
    public synchronized String peek(String key) {
        Entry e = entries.get(norm(key));
        return e == null ? null : e.raw;
    }

    public synchronized long ttlMs() {
        return ttlMs;
    }

    public synchronized int hits() {
        return hits;
    }

    public synchronized int misses() {
        return misses;
    }

    public synchronized int failures() {
        return failures;
    }

    public synchronized int invalidations() {
        return invalidations;
    }

    public synchronized void resetStats() {
        hits = 0;
        misses = 0;
        failures = 0;
        invalidations = 0;
    }
}
