package io.github.daqinshihuang.sesame.model.task.antMember;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * 会员（antMember）统一时钟：北京业务日日界 + 每日标记的「业务日命名空间」。
 *
 * <p>现状问题（antMember/ 模块）：
 * <ul>
 *   <li>会员主链路 {@code AntMember.java}（14 处 has + 15 处 flag）与
 *       {@code BaseAntMember.java}（7 处 has + 7 处 flag）直接读写
 *       {@code Status.hasFlagToday / flagToday}：会员签到、黑名单初始化、积分凭证领取、
 *       权益库刷新、黄金票收取/签到/首页/福利/消费、游戏中心签到、芝麻信用任务、
 *       芝麻粒签到、快递福利任务、任务列表失败/完成/跳过等全部共用本地时区日界；</li>
 *   <li>改手机时区、跨零点前后，Status 的重置与北京时间服务端换日不同步：
 *       要么「服务端已换日、本地标记还没清」导致当天任务被跳过，要么
 *       「本地已清、服务端未换日」导致重复请求触发 1009 限流；</li>
 *   <li>这些标记同时混用「今日已完成」「今日被限流」「今日不可用」「今日跳过」四种语义，
 *       加上不落盘不按账号隔离，重启后状态不可解释。</li>
 * </ul>
 *
 * <p>本类固定 {@link #BUSINESS_TZ}（Asia/Shanghai），并提供
 * {@link #dayScoped(String, long)}：把每日标记放进 {@code tag@yyyy-MM-dd} 业务日命名空间，
 * 次日北京 0 点后自然不命中，不再依赖 Status 的重置时机。
 *
 * <p>所有方法显式接收 {@code nowMillis}，不读系统默认时区。纯逻辑类，无 Android / Xposed 依赖。
 */
public final class MemberClock {

    /** 会员业务时区：北京时间。日界以此为准。 */
    public static final TimeZone BUSINESS_TZ = TimeZone.getTimeZone("Asia/Shanghai");
    /** 一天的毫秒数（业务时区无夏令时）。 */
    public static final long DAY_MS = 24L * 60L * 60L * 1000L;

    private MemberClock() {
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
