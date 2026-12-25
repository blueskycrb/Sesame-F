package io.github.daqinshihuang.sesame.model.task.goldenbeans;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * 金豆夺宝（goldenbeans）统一时钟：北京业务日日界 + 每日标记的「业务日命名空间」。
 *
 * <p>现状问题（goldenbeans/ 模块）：
 * <ul>
 *   <li>签到标记 {@code goldenBeans::sign::*}、常用来访 {@code goldenBeans::changYongFangWen::*}、
 *       游戏上报 {@code goldenBeans::game::* / vendor::* / gc::*}、真人提示 {@code goldenBeans::manual::*}、
 *       乐园跳过 {@code goldenBeans::gameSkip::*}、商城 {@code goldenBeans::mallCatalogue /
 *       mallExchange::*}、换豆额度 {@code goldenBeans::manureExchangeAmount / sesameExchangeBeanAmount}、
 *       黑名单初始化 {@code BlackList::initGoldenBeans} 全部直接读写 {@code Status.hasFlagToday /
 *       flagToday / getIntFlagToday / setIntFlagToday}。什么时候清空取决于 Status 的日期口径
 *       （{@code TimeUtil.isLessThanSecondOfDays} 用默认时区 Calendar）；用户改时区或跨零点时，
 *       会出现「服务端已换日、本地标记还没清」或「本地已清、服务端仍按旧日限制」的错位；</li>
 *   <li>{@code Status.getIntFlagToday / setIntFlagToday} 读取时没有先对齐当前账号
 *       （未调用 ensureLoadedForCurrentUid），换豆额度/商城次数存在读到上一账号计数或
 *       把 A 账号计数写入 B 账号状态窗口的风险。</li>
 * </ul>
 *
 * <p>本类固定 {@link #BUSINESS_TZ}（Asia/Shanghai），并提供
 * {@link #dayScoped(String, long)}：把每日标记放入 {@code tag@yyyy-MM-dd} 业务日命名空间，
 * 次日北京 0 点后自然不命中，不再依赖 Status 的重置时机。
 *
 * <p>所有方法显式接收 {@code nowMillis}，不读系统默认时区。纯逻辑类，无 Android / Xposed 依赖。
 */
public final class GoldenBeansClock {

    /** 支付宝业务时区：北京时间。金豆的日界以此为准。 */
    public static final TimeZone BUSINESS_TZ = TimeZone.getTimeZone("Asia/Shanghai");
    /** 一天的毫秒数（业务时区无夏令时）。 */
    public static final long DAY_MS = 24L * 60L * 60L * 1000L;

    private GoldenBeansClock() {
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
        String s = String.valueOf(v);
        while (s.length() < 4) {
            s = "0" + s;
        }
        return s;
    }
}
