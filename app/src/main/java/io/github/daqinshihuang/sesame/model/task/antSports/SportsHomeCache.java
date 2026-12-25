package io.github.daqinshihuang.sesame.model.task.antSports;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 运动（antSports）「轮内快照缓存」：把同一轮里重复拉取的基础信息 / 能量余额 / 地图列表 /
 * 俱乐部首页 / 路线主题树 / 能量球模块 / 任务面板 / 邮件列表 / 步数快照合并成一次请求。
 *
 * <p>现状问题（antSports/ 模块）：
 * <ul>
 *   <li>{@code AntSportsRpcCall.queryBaseinfo()} 在 {@code healthIslandInfo}、
 *       {@code queryBaseInfoAndProcess}、{@code queryMapListSwitch} 三处直调；
 *       而 {@code queryMapListSwitch} 切岛后还会递归 {@code queryBaseInfoAndProcess()}，
 *       一轮最多 4 次；{@code queryMapList()} 在 {@code healthIslandInfo} 与
 *       {@code queryMapListSwitch} 各拉一次；</li>
 *   <li>{@code queryUserEnergy()} 每次都直调 {@code queryUserAccount()}，
 *       却被写在能量泵/建造 while 循环条件里：每轮迭代 2 次、循环前后再各 1~2 次，
 *       单轮可达十余次余额查询；</li>
 *   <li>{@code getWalkPathMinCompleteCount()} 与 {@code routeInfo()} 各自全量遍历
 *       「主题 → 世界地图 → 城市 → 线路」，且开启「全主题路线」时 {@code walk()} 的
 *       do-while 每圈都会重新调用 {@code getWalkPathMinCompleteCount()}，路线树整棵重扫；</li>
 *   <li>{@code queryClubHome()} 在俱乐部首页与 {@code queryMemberPriceRanking()} 各一次，
 *       且每个可购买空房都会在 {@code queryMemberPriceRanking(roomId)} 里重新拉一次俱乐部首页；</li>
 *   <li>{@code hasTreasureBox()} 在 {@code walkGo} 每次循环都被调用并直调
 *       {@code queryMailList()}；{@code queryWalkStep()} 在 {@code run()} 里写死两次
 *       （步数推送同步 + 行走捐）；{@code queryCoinTaskPanel()} 在
 *       {@code initAntSportsTaskListMap} 与 {@code sportsTasks} 各一次。</li>
 * </ul>
 *
 * <p>用法：多个具名槽位各自 TTL（默认 30 秒），加载结果为空/异常不写缓存并返回 null；
 * 写操作（行走、切岛、能量泵、建造、领取奖励、训练/抢购、加入路线、签到、捐步）后按 key
 * {@link #invalidate(String)} 或 {@link #invalidatePrefix(String)} 失效，跨轮在
 * {@code run()} 开头 {@link #invalidateAll()} 清空。
 *
 * <p>纯逻辑类，无 Android / Xposed 依赖，线程安全。
 */
public final class SportsHomeCache {

    /** 快照加载器：返回原始响应字符串。 */
    public interface Loader {
        String load();
    }

    /** 健康岛基础信息 / 当前岛 queryBaseinfo。 */
    public static final String KEY_BASE_INFO = "baseInfo";
    /** 能量余额 queryUserAccount。 */
    public static final String KEY_USER_ACCOUNT = "userAccount";
    /** 健康岛地图列表 queryMapList。 */
    public static final String KEY_MAP_LIST = "mapList";
    /** 抢好友俱乐部首页 queryClubHome。 */
    public static final String KEY_CLUB_HOME = "clubHome";
    /** 行走路线主题列表 queryThemeList。 */
    public static final String KEY_THEME_LIST = "themeList";
    /** 运动币任务面板 queryCoinTaskPanel。 */
    public static final String KEY_COIN_TASK_PANEL = "coinTaskPanel";
    /** 运动邮件列表 queryMailList（宝箱计数）。 */
    public static final String KEY_MAIL_LIST = "mailList";
    /** 今日步数 queryWalkStep。 */
    public static final String KEY_WALK_STEP = "walkStep";
    /** 训练道具 queryTrainItem。 */
    public static final String KEY_TRAIN_ITEM = "trainItem";
    /** 前缀：主题世界地图 worldMap:themeId。 */
    public static final String PREFIX_WORLD_MAP = "worldMap:";
    /** 前缀：城市线路 cityPath:cityId。 */
    public static final String PREFIX_CITY_PATH = "cityPath:";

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

    public SportsHomeCache() {
        this(DEFAULT_TTL_MS);
    }

    public SportsHomeCache(long ttlMs) {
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

    /** 按前缀失效（例如主题/城市树变更时清掉全部 worldMap:/cityPath: 槽位）。 */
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
