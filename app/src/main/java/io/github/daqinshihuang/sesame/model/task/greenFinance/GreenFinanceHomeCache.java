package io.github.daqinshihuang.sesame.model.task.greenFinance;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 绿色经营（greenFinance）「轮内快照缓存」：把同一轮里重复拉取的经营首页 / 签到查询 /
 * 打卡项列表 / 过期金币 / 捐助项目 / 好友排行 / 好友积分 / 推广任务列表合并成一次请求。
 *
 * <p>现状问题（greenFinance/ 模块）：
 * <ul>
 *   <li>{@code GreenFinance.signIn} 每个场景先 {@code signInQuery} 判断，触发成功后再
 *       {@code signInQuery} 回读确认；两个场景共 4 次查询，直接重复拉取；</li>
 *   <li>{@code doTick} 每个行为类型先 {@code queryUserTickItem} 取待打卡项，
 *       逐条 {@code submitTick} 后再整页 {@code queryUserTickItem} 回读，5 类行为共 10 次查询；</li>
 *   <li>{@code donation} 捐助前 {@code queryExpireMcaPoint(1)}、捐完后再查一次；</li>
 *   <li>{@code batchStealFriend} 每页 {@code queryRankingList}、每个好友
 *       {@code queryGuestIndexPoints}，翻页或重试时同一好友/同一页被反复拉取；</li>
 *   <li>{@code BasePromoTaskRpcCall.doTask} 每轮都重新 {@code taskQuery}，任务触发后
 *       列表状态已变化却没有失效控制。</li>
 * </ul>
 *
 * <p>用法：多个具名槽位各自 TTL（默认 30 秒）；加载结果为空/异常不写缓存并返回 null；
 * 写操作（签到触发、提交打卡、捐助、收好友金币、任务触发）后按 key
 * {@link #invalidate(String)} 或 {@link #invalidatePrefix(String)} 失效，再回读校验；
 * 跨轮在 {@code run()} 开头 {@link #invalidateAll()} 清空。
 *
 * <p>纯逻辑类，无 Android / Xposed 依赖，线程安全。
 */
public final class GreenFinanceHomeCache {

    /** 快照加载器：返回原始响应字符串。 */
    public interface Loader {
        String load();
    }

    /** 经营首页 greenFinanceIndex。 */
    public static final String KEY_INDEX = "index";
    /** 即将过期金币 queryExpireMcaPoint(1)。 */
    public static final String KEY_EXPIRE = "expirePoint";
    /** 可捐助项目 queryAllDonationProjectNew。 */
    public static final String KEY_DONATION_PROJECTS = "donationProjects";
    /** 前缀：签到查询 signInQuery(sceneId)。 */
    public static final String PREFIX_SIGN_IN = "signIn:";
    /** 前缀：打卡项列表 queryUserTickItem(type)。 */
    public static final String PREFIX_TICK = "tick:";
    /** 前缀：好友排行页 queryRankingList(startIndex)。 */
    public static final String PREFIX_RANKING = "ranking:";
    /** 前缀：好友积分 queryGuestIndexPoints(friendId)。 */
    public static final String PREFIX_FRIEND = "friend:";
    /** 前缀：推广任务列表 taskQuery(appletId)。 */
    public static final String PREFIX_TASK_QUERY = "promoTask:";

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

    public GreenFinanceHomeCache() {
        this(DEFAULT_TTL_MS);
    }

    public GreenFinanceHomeCache(long ttlMs) {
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
        String k = norm(key);
        if (k.isEmpty() || raw == null || raw.trim().isEmpty()) {
            return;
        }
        entries.put(k, new Entry(raw, nowMillis));
    }

    /** 失效单个槽位（写操作后调用）。 */
    public synchronized void invalidate(String key) {
        entries.remove(norm(key));
        invalidations++;
    }

    /** 按前缀失效（例如提交打卡后清掉该类型的 tick: 槽位）。 */
    public synchronized void invalidatePrefix(String prefix) {
        String p = norm(prefix);
        if (p.isEmpty()) {
            return;
        }
        entries.keySet().removeIf(k -> k.startsWith(p));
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

    public synchronized int size() {
        return entries.size();
    }

    public synchronized void resetStats() {
        hits = 0;
        misses = 0;
        failures = 0;
        invalidations = 0;
    }
}
