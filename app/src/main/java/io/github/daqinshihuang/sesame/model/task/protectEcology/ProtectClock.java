package io.github.daqinshihuang.sesame.model.task.protectEcology;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * 保护生态（protectEcology）统一时钟：把「今天」「跨天」「日界」统一到业务时区（北京时间）。
 *
 * <p>现状问题：
 * <ul>
 *   <li>保护地每日次数记在 {@code Status.exchangeReserveLogList}，其跨天判定走
 *       {@code TimeUtil.isLessThanSecondOfDays} → {@code Calendar.getInstance()} 的<b>手机本地时区</b>；</li>
 *   <li>用户出境/手动改时区后，日界提前或延后：北京时间 0 点已过但本地仍是昨天，
 *       当日已保护次数不清零（该做的做不了），或本地先跨天（次数提前放行，服务端仍按北京时间判上限）。</li>
 * </ul>
 *
 * <p>本类所有方法显式接收 {@code nowMillis} 与 {@link TimeZone}，默认固定
 * {@link #BUSINESS_TZ}（Asia/Shanghai），不读系统默认时区，行为确定、可独立单测。
 *
 * <p>纯逻辑类，无 Android / Xposed 依赖。
 */
public final class ProtectClock {

    /** 支付宝业务时区：北京时间。生态保护的每日次数/日界以此为准。 */
    public static final TimeZone BUSINESS_TZ = TimeZone.getTimeZone("Asia/Shanghai");

    private ProtectClock() {
    }

    /** 业务时区下的小时（0-23）。 */
    public static int hourOfDay(long nowMillis, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(nowMillis);
        return c.get(Calendar.HOUR_OF_DAY);
    }

    public static int hourOfDay(long nowMillis) {
        return hourOfDay(nowMillis, BUSINESS_TZ);
    }

    /** 业务时区下的「今天」键 yyyy-MM-dd，用于每日配额跨天判定。 */
    public static String todayKey(long nowMillis, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(nowMillis);
        return pad4(c.get(Calendar.YEAR)) + "-" + pad2(c.get(Calendar.MONTH) + 1) + "-" + pad2(c.get(Calendar.DAY_OF_MONTH));
    }

    public static String todayKey(long nowMillis) {
        return todayKey(nowMillis, BUSINESS_TZ);
    }

    /** 业务时区下当天 0 点的时间戳。 */
    public static long startOfDay(long nowMillis, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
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
        Calendar c = Calendar.getInstance(tz);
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

    private static String pad2(int v) {
        return v < 10 ? "0" + v : String.valueOf(v);
    }

    private static String pad4(int v) {
        if (v < 1000) {
            return pad2(v / 100) + pad2(v % 100);
        }
        return String.valueOf(v);
    }
}
