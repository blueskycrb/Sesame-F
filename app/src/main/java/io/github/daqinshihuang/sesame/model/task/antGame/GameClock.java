package io.github.daqinshihuang.sesame.model.task.antGame;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * 游戏中心（antGame）统一时钟：北京业务日日界。
 *
 * <p>现状问题（antGame/ 模块）：
 * <ul>
 *   <li>{@code GameTask} 的令牌复用窗口、{@code GameSpecStore} 的学习记录、
 *       每日上报次数全部直接使用 {@code System.currentTimeMillis()} 差值，
 *       没有统一的业务日概念——跨零点、改手机时区、切号后无法按「北京业务日」收敛；</li>
 *   <li>游戏服（gamesapi2 / 各厂商）按北京时间换日，若本地时区不是东八区，
 *       预算跨天时点会与服务端错位；</li>
 *   <li>日志/标记没有统一的日命名空间，无法实现「当天只尝试一次」。</li>
 * </ul>
 *
 * <p>本类固定 {@link #BUSINESS_TZ}（Asia/Shanghai），提供
 * {@link #todayKey(long)} 与 {@link #dayScoped(String, long)}（输出 {@code tag@yyyy-MM-dd}）。
 * 所有方法显式接收 {@code nowMillis}，不读系统默认时区。纯逻辑类，无 Android / Xposed 依赖。
 */
public final class GameClock {

    /** 游戏中心业务时区：北京时间。日界以此为准。 */
    public static final TimeZone BUSINESS_TZ = TimeZone.getTimeZone("Asia/Shanghai");
    /** 一天的毫秒数（业务时区无夏令时）。 */
    public static final long DAY_MS = 24L * 60L * 60L * 1000L;

    private GameClock() {
    }

    /** 业务时区下的小时（0-23）。 */
    public static int hourOfDay(long nowMillis, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz == null ? BUSINESS_TZ : tz);
        c.setTimeInMillis(nowMillis);
        return c.get(Calendar.HOUR_OF_DAY);
    }

    public static int hourOfDay(long nowMillis) {
        return hourOfDay(nowMillis, BUSINESS_TZ);
    }

    /** 业务时区下的「今天」键 yyyy-MM-dd。 */
    public static String todayKey(long nowMillis, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz == null ? BUSINESS_TZ : tz);
        c.setTimeInMillis(nowMillis);
        return pad4(c.get(Calendar.YEAR)) + "-" + pad2(c.get(Calendar.MONTH) + 1) + "-"
                + pad2(c.get(Calendar.DAY_OF_MONTH));
    }

    public static String todayKey(long nowMillis) {
        return todayKey(nowMillis, BUSINESS_TZ);
    }

    /**
     * 每日标记放进「业务日命名空间」：返回 {@code tag@yyyy-MM-dd}。
     * 次日北京 0 点后再查同一 {@code tag} 自然不命中，等价于按业务日自动重置。
     */
    public static String dayScoped(String tag, long nowMillis) {
        String t = tag == null ? "" : tag.trim();
        return t + "@" + todayKey(nowMillis);
    }

    /** 业务时区下当天 0 点的时间戳。 */
    public static long startOfDay(long nowMillis, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz == null ? BUSINESS_TZ : tz);
        c.setTimeInMillis(nowMillis);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    public static long startOfDay(long nowMillis) {
        return startOfDay(nowMillis, BUSINESS_TZ);
    }

    /** 业务时区下次日 0 点的时间戳。 */
    public static long startOfNextDay(long nowMillis, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz == null ? BUSINESS_TZ : tz);
        c.setTimeInMillis(startOfDay(nowMillis, tz));
        c.add(Calendar.DATE, 1);
        return c.getTimeInMillis();
    }

    public static long startOfNextDay(long nowMillis) {
        return startOfNextDay(nowMillis, BUSINESS_TZ);
    }

    /** 距离业务日界（次日 0 点）还剩多少毫秒。 */
    public static long millisUntilNextDay(long nowMillis, TimeZone tz) {
        return Math.max(0L, startOfNextDay(nowMillis, tz) - nowMillis);
    }

    public static long millisUntilNextDay(long nowMillis) {
        return millisUntilNextDay(nowMillis, BUSINESS_TZ);
    }

    /** 两个时间戳在业务时区下是否同一天。 */
    public static boolean isSameDay(long a, long b, TimeZone tz) {
        return todayKey(a, tz).equals(todayKey(b, tz));
    }

    public static boolean isSameDay(long a, long b) {
        return isSameDay(a, b, BUSINESS_TZ);
    }

    /** 已保存的日 key 是否已过期（不是当前业务日）。null/空白视为过期。 */
    public static boolean isExpired(String dayKey, long nowMillis) {
        return dayKey == null || !todayKey(nowMillis).equals(dayKey.trim());
    }

    private static String pad2(int v) {
        return v < 10 ? "0" + v : String.valueOf(v);
    }

    private static String pad4(int v) {
        String s = String.valueOf(v);
        while (s.length() < 4) {
            s = "0" + s;
        }
        return s;
    }
}
