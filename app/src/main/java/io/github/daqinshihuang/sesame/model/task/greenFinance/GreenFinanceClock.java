package io.github.daqinshihuang.sesame.model.task.greenFinance;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.IsoFields;
import java.util.Calendar;
import java.util.TimeZone;

/**
 * 绿色经营（greenFinance）统一时钟：北京业务日日界 + 周界 + 每日/每周标记的业务命名空间。
 *
 * <p>现状问题（greenFinance/ 模块）：
 * <ul>
 *   <li>{@code GreenFinance.java} 直接调用 8 处 {@code Status.hasFlagToday}、6 处
 *       {@code Status.flagToday}（签到场景、5 类行为打卡、捐助、好友金币完成），
 *       全部走 Status 按手机本地时区的跨天重置；</li>
 *   <li>好友金币完成态还用 {@code Status.canGreenFinancePointFriend / greenFinancePointFriend}
 *       这个持久化布尔量，同样只随本地时区的 {@code updateDay} 清空；</li>
 *   <li>评级奖品用 {@code Status.canGreenFinancePrizesMap / TimeUtil.getWeekNumber(new Date())}，
 *       周编号按默认时区 Calendar 计算，跨年同周号还会撞号（缺少年份）；</li>
 *   <li>改手机时区、跨北京零点前后、切号时，本地日界与服务端换日不同步：
 *       要么服务端已换日而标记未清（整天跳过任务），要么本地已清而服务端未换日
 *       （重复请求触发 1009 / 上限）。</li>
 * </ul>
 *
 * <p>本类固定 {@link #BUSINESS_TZ}（Asia/Shanghai），提供
 * {@link #dayScoped(String, long)}（输出 {@code tag@yyyy-MM-dd}）与
 * {@link #weekScoped(String, long)}（输出 {@code tag@yyyy-Www}，ISO 周且带周年份）。
 * 所有方法显式接收 {@code nowMillis}，不读系统默认时区。纯逻辑类，无 Android / Xposed 依赖。
 */
public final class GreenFinanceClock {

    /** 绿色经营业务时区：北京时间。日界与周界以此为准。 */
    public static final TimeZone BUSINESS_TZ = TimeZone.getTimeZone("Asia/Shanghai");
    /** 一天的毫秒数（业务时区无夏令时）。 */
    public static final long DAY_MS = 24L * 60L * 60L * 1000L;

    private GreenFinanceClock() {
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
     * 每日标记放进「业务日命名空间」：返回 {@code tag@yyyy-MM-dd}。
     * 次日北京 0 点后再查同一 {@code tag} 自然不命中，等价于按业务日自动重置。
     */
    public static String dayScoped(String tag, long nowMillis) {
        String t = tag == null ? "" : tag.trim();
        return t + "@" + todayKey(nowMillis);
    }

    /** 业务时区下的 ISO 周键，例如 {@code 2026-W52}（含周年份，跨年不撞号）。 */
    public static String weekKey(long nowMillis, TimeZone tz) {
        TimeZone zone = tz == null ? BUSINESS_TZ : tz;
        LocalDate date = Instant.ofEpochMilli(nowMillis).atZone(ZoneId.of(zone.getID())).toLocalDate();
        int weekYear = date.get(IsoFields.WEEK_BASED_YEAR);
        int week = date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
        return pad4(weekYear) + "-W" + pad2(week);
    }

    public static String weekKey(long nowMillis) {
        return weekKey(nowMillis, BUSINESS_TZ);
    }

    /** 每周标记放进「业务周命名空间」：返回 {@code tag@yyyy-Www}。 */
    public static String weekScoped(String tag, long nowMillis) {
        String t = tag == null ? "" : tag.trim();
        return t + "@" + weekKey(nowMillis);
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

    /** 两个时间戳在业务时区下是否同一 ISO 周。 */
    public static boolean isSameWeek(long a, long b, TimeZone tz) {
        return weekKey(a, tz).equals(weekKey(b, tz));
    }

    public static boolean isSameWeek(long a, long b) {
        return isSameWeek(a, b, BUSINESS_TZ);
    }

    /** 业务时区下当天最后一毫秒，用于查询当天截止前到期的金币。 */
    public static long endOfDay(long nowMillis) {
        return startOfNextDay(nowMillis) - 1;
    }

    /** 已保存的日 key 是否已过期（不是当前业务日）。null/空白视为过期。 */
    public static boolean isExpired(String dayKey, long nowMillis) {
        return dayKey == null || !todayKey(nowMillis).equals(dayKey.trim());
    }

    /** 已保存的周 key 是否已过期（不是当前业务周）。null/空白视为过期。 */
    public static boolean isWeekExpired(String weekKey, long nowMillis) {
        return weekKey == null || !weekKey(nowMillis).equals(weekKey.trim());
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
