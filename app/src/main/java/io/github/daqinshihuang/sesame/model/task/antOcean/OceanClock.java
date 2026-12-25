package io.github.daqinshihuang.sesame.model.task.antOcean;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * 神奇海洋（antOcean）统一时钟：业务时区日界 + 每日标记的「业务日命名空间」。
 *
 * <p>现状问题（AntOcean.java）：
 * <ul>
 *   <li>海洋的每日开关（{@code Ocean::FISH_APPRAISE_LIMIT}、{@code Ocean::HELP_CLEAN_ALL_FRIEND_LIMIT}、
 *       {@code Ocean::ANSWER_QUESTION}、{@code Ocean::ANTAIFISH_TaskAward}）直接读写
 *       {@link io.github.daqinshihuang.sesame.util.Status#hasFlagToday(String)} /
 *       {@code Status.flagToday(String)}，跨天清空依赖 {@code Status} 的日期口径（手机本地时区）；
 *       用户改手机时区后，凌晨/跨天时段会提前放行或延后重置；</li>
 *   <li>同一轮里多处按「现在」判断当天状态，没有统一口径；落盘的每日预算（DailyBudget）
 *       也需要同一套业务日 key，否则预算与开关可能在不同时刻翻篇。</li>
 * </ul>
 *
 * <p>本类统一固定 {@link #BUSINESS_TZ}（Asia/Shanghai），并给出
 * {@link #dayScoped(String, long)}：把每日标记放到「tag@yyyy-MM-dd」业务日命名空间里，
 * 使标记天然按北京日期过期，不再受手机时区与 {@code Status} 重置时机影响。
 *
 * <p>所有方法显式接收 {@code nowMillis} 与 {@link TimeZone}，不读系统默认时区。
 * 纯逻辑类，无 Android / Xposed 依赖。
 */
public final class OceanClock {

    /** 支付宝业务时区：北京时间。神奇海洋的日界以此为准。 */
    public static final TimeZone BUSINESS_TZ = TimeZone.getTimeZone("Asia/Shanghai");
    /** 一天的毫秒数（业务时区无夏令时）。 */
    public static final long DAY_MS = 24L * 60L * 60L * 1000L;

    private OceanClock() {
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

    /** 业务时区下的「今天」键 yyyy-MM-dd。 */
    public static String todayKey(long nowMillis, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(nowMillis);
        return pad4(c.get(Calendar.YEAR)) + "-" + pad2(c.get(Calendar.MONTH) + 1) + "-"
                + pad2(c.get(Calendar.DAY_OF_MONTH));
    }

    public static String todayKey(long nowMillis) {
        return todayKey(nowMillis, BUSINESS_TZ);
    }

    /**
     * 把每日标记放进「业务日命名空间」：返回 {@code tag@yyyy-MM-dd}。
     * 次日北京 0 点后再查同一个 {@code tag} 自然不命中，等价于按业务日自动重置。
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

    /** 已保存的日 key 是否已过期（不是当前业务日）。null/空白视为过期。 */
    public static boolean isExpired(String dayKey, long nowMillis) {
        return dayKey == null || !todayKey(nowMillis).equals(dayKey.trim());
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
