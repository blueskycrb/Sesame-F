package io.github.daqinshihuang.sesame.model.task.antMember;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 会员（antMember）「轮内快照缓存」：把同一轮里重复拉取的会员首页 / 签到日历 /
 * 积分凭证页 / 黄金票首页 / 游戏中心首页 / 福利金首页与任务列表 / 积分球列表
 * 合并成一次请求。
 *
 * <p>现状问题（antMember/ 模块）：
 * <ul>
 *   <li>{@code AntMemberRpcCall.queryPointCert(page, pageSize)} 在 {@code initMemberTaskListMap}
 *       分页、{@code queryPointCert} 领奖分页、{@code probePointCertStatus} 复核探针三处各自直连；
 *       每确认一条失败凭证都会把 1..page 页重新完整拉一遍，且页面之间固定 sleep(500)；</li>
 *   <li>{@code AntMemberRpcCall.queryHome()} 在 {@code collectSesame}、{@code handleGrowthGuideTasks}
 *       等处反复拉取，同一轮里会员首页内容不变；</li>
 *   <li>{@code queryGoldTicketHome()} 在 {@code goldTicket()}、{@code doGoldTicketSignIn}、
 *       {@code handleGoldTicketHomeTasks}、{@code doGoldTicketConsume} 每步完成后都重新拉一次；</li>
 *   <li>{@code queryPointBallList()} 在游戏中心取数与 {@code checkAndDoSignIn} 各一次；</li>
 *   <li>{@code BaseAntMember} 已有 signPage/queryAll 的 60s 静态缓存，但字段无锁、跨日未失效，
 *       且没有覆盖上述 RPC。</li>
 * </ul>
 *
 * <p>用法：多个具名槽位各自 TTL（默认 30 秒），加载结果为空/异常不写缓存并返回 null；
 * 写操作（签到、领取积分凭证、任务执行、黄金票收取/消费、福利金签到）后按 key
 * {@link #invalidate(String)} 或 {@link #invalidatePrefix(String)} 失效，跨轮在
 * {@code run()} 开头 {@link #invalidateAll()} 清空。
 *
 * <p>纯逻辑类，无 Android / Xposed 依赖，线程安全。
 */
public final class MemberHomeCache {

    /** 快照加载器：返回原始响应字符串。 */
    public interface Loader {
        String load();
    }

    /** 会员首页 queryHome。 */
    public static final String KEY_MEMBER_HOME = "memberHome";
    /** 会员签到日历 queryMemberSigninCalendar。 */
    public static final String KEY_SIGN_CALENDAR = "signCalendar";
    /** 黄金票首页 queryGoldTicketHome。 */
    public static final String KEY_GOLD_TICKET_HOME = "goldTicketHome";
    /** 游戏中心首页 gameCenterHomePage。 */
    public static final String KEY_GAME_CENTER_HOME = "gameCenterHome";
    /** 福利金首页 queryWelfareHome。 */
    public static final String KEY_WELFARE_HOME = "welfareHome";
    /** 福利金任务列表 taskQuery。 */
    public static final String KEY_WELFARE_TASK = "welfareTask";
    /** 积分球列表 queryPointBallList。 */
    public static final String KEY_POINT_BALL_LIST = "pointBallList";
    /** 前缀：积分凭证分页 certPage:page:size。 */
    public static final String PREFIX_CERT_PAGE = "certPage:";
    /** 前缀：信用反馈列表 creditFeedback。 */
    public static final String PREFIX_CREDIT_FEEDBACK = "creditFeedback";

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

    public MemberHomeCache() {
        this(DEFAULT_TTL_MS);
    }

    public MemberHomeCache(long ttlMs) {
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

    /** 按前缀失效（例如凭证领取后清掉全部 certPage: 槽位）。 */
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
