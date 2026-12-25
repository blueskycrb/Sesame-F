package io.github.daqinshihuang.sesame.model.task.antDodo;

import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * 神奇物种（antDodo）统一时钟：业务时区日界 + 图鉴结束日期严格解析。
 *
 * <p>现状问题（AntDodo.java）：
 * <ul>
 *   <li>{@code getEndDateTime()} 把 {@code endDate + " 23:59:59"} 交给
 *       {@code Log.timeToStamp}，后者固定用 {@code yyyy.MM.dd HH:mm:ss} 按<b>手机本地时区</b>解析，
 *       解析失败时静默返回「当前时间」——一旦服务端给的是 {@code yyyy-MM-dd}，
 *       {@code isLastDay()} 就恒为 true，「专辑最后一天才用道具」的策略整轮失效；</li>
 *   <li>每日持卡数缓存键用 {@code Log.getFormatDate()}（本地时区日期），
 *       与 {@code Status.flagToday} 的跨天口径在改时区后会错位；</li>
 *   <li>每次判断是否最后一天都重新发一次 {@code homePage()}（在 propList 循环里逐道具调用）。</li>
 * </ul>
 *
 * <p>本类所有方法显式接收 {@code nowMillis} 与 {@link TimeZone}，默认固定
 * {@link #BUSINESS_TZ}（Asia/Shanghai），不读系统默认时区；日期解析采用完整串匹配、
 * 失败返回 0（绝不回退当前时间）。
 *
 * <p>纯逻辑类，无 Android / Xposed 依赖。
 */
public final class DodoClock {

    /** 支付宝业务时区：北京时间。神奇物种的日界/图鉴结束时间以此为准。 */
    public static final TimeZone BUSINESS_TZ = TimeZone.getTimeZone("Asia/Shanghai");
    public static final long DAY_MS = 24L * 60L * 60L * 1000L;

    private static final String[] DATE_TIME_PATTERNS = {
            "yyyy-MM-dd HH:mm:ss",
            "yyyy.MM.dd HH:mm:ss",
            "yyyy/MM/dd HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm",
            "yyyy.MM.dd HH:mm"
    };

    private static final String[] DATE_PATTERNS = {
            "yyyy-MM-dd",
            "yyyy.MM.dd",
            "yyyy/MM/dd"
    };

    private DodoClock() {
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

    /** 业务时区下的「今天」键 yyyy-MM-dd，用于每日缓存键与跨天判定。 */
    public static String todayKey(long nowMillis, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(nowMillis);
        return pad4(c.get(Calendar.YEAR)) + "-" + pad2(c.get(Calendar.MONTH) + 1) + "-" + pad2(c.get(Calendar.DAY_OF_MONTH));
    }

    public static String todayKey(long nowMillis) {
        return todayKey(nowMillis, BUSINESS_TZ);
    }

    /**
     * 业务日作用域标记：把每日标记放到「tag@yyyy-MM-dd」命名空间，
     * 使其天然按北京日期过期，不受手机时区与 {@code Status} 重置时机影响。
     */
    public static String dayScoped(String tag, long nowMillis) {
        String t = tag == null ? "" : tag.trim();
        return t + "@" + todayKey(nowMillis);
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

    /**
     * 严格解析图鉴结束日期 {@code endDate}。
     * <p>服务端可能返回 {@code yyyy-MM-dd}、{@code yyyy.MM.dd} 或带时分秒的形式：
     * 纯日期按业务时区当日 23:59:59 收口；解析失败返回 0，由调用方明确处理，
     * 绝不静默退回当前时间。
     */
    public static long parseEndDate(String raw) {
        return parseEndDate(raw, BUSINESS_TZ);
    }

    public static long parseEndDate(String raw, TimeZone tz) {
        if (raw == null) {
            return 0L;
        }
        String s = raw.trim();
        if (s.isEmpty()) {
            return 0L;
        }
        for (String pattern : DATE_TIME_PATTERNS) {
            long v = parseStrict(pattern, s, tz);
            if (v > 0L) {
                return v;
            }
        }
        for (String pattern : DATE_PATTERNS) {
            long v = parseStrict(pattern, s, tz);
            if (v > 0L) {
                return v + DAY_MS - 1000L; // 当日 23:59:59
            }
        }
        return 0L;
    }

    private static long parseStrict(String pattern, String s, TimeZone tz) {
        SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.CHINA);
        format.setTimeZone(tz);
        format.setLenient(false);
        ParsePosition pos = new ParsePosition(0);
        Date d = format.parse(s, pos);
        if (d == null || pos.getIndex() != s.length()) {
            return 0L;
        }
        return d.getTime();
    }

    /**
     * 是否处于图鉴最后一天（含已过结束时间的情况）。
     * <p>以严格解析结果为准；解析失败返回 false——宁可不用稀缺道具，也不能像旧实现那样回退当前时间、
     * 把「最后一天」误判为恒真。
     */
    public static boolean isLastDay(String endDate, long nowMillis) {
        long end = parseEndDate(endDate);
        if (end <= 0L) {
            return false;
        }
        return nowMillis >= end - DAY_MS;
    }

    public static boolean isLastDay(String endDate, long nowMillis, TimeZone tz) {
        long end = parseEndDate(endDate, tz);
        if (end <= 0L) {
            return false;
        }
        return nowMillis >= end - DAY_MS;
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
