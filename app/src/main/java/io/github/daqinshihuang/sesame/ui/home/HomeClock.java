package io.github.daqinshihuang.sesame.ui.home;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 「首页」业务时钟：固定北京时间（Asia/Shanghai）的日界、业务日 key 与跨天判定。
 *
 * <p>现状问题（首页相关代码）：
 * <ul>
 *   <li>首页统计的「今日」由 {@code Statistics.updateDayOf(Calendar.getInstance())} 按本机默认时区归零，
 *       而模块侧按北京时间落盘，设备不在东八区时跨天附近「今日」与落盘对不上；</li>
 *   <li>主题首页的每日历史 {@code HomeStyles.recordDay} / {@code ThemeHostBridge.buildIllustratedHistories}
 *       各自 {@code LocalDate.now()}、{@code LocalDate.now(ZoneId.of("Asia/Shanghai"))}，同一页出现两套日界；</li>
 *   <li>刷新节流与轮询退避都需要「今天 key 变了没有」这一显式判定，原先只能靠比较两次 millis。</li>
 * </ul>
 *
 * <p>本类只做纯计算：所有方法显式接收毫秒时间戳，不读系统时钟、不读默认时区，
 * 无 Android / Xposed 依赖。
 */
public final class HomeClock {

    /** 业务时区：与模块侧统计/历史归档的每日重置口径一致。 */
    public static final ZoneId BUSINESS_TZ = ZoneId.of("Asia/Shanghai");

    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private HomeClock() {
    }

    /** 北京业务日 key：{@code yyyy-MM-dd}。 */
    public static String todayKey(long nowMillis) {
        return Instant.ofEpochMilli(nowMillis).atZone(BUSINESS_TZ).format(DAY_FORMAT);
    }

    /** 当日北京时间 00:00:00.000 的毫秒时间戳。 */
    public static long startOfDay(long nowMillis) {
        return Instant.ofEpochMilli(nowMillis).atZone(BUSINESS_TZ)
                .toLocalDate().atStartOfDay(BUSINESS_TZ).toInstant().toEpochMilli();
    }

    /** 下一个北京业务日 00:00:00.000 的毫秒时间戳。 */
    public static long startOfNextDay(long nowMillis) {
        return Instant.ofEpochMilli(nowMillis).atZone(BUSINESS_TZ)
                .toLocalDate().plusDays(1).atStartOfDay(BUSINESS_TZ).toInstant().toEpochMilli();
    }

    /** 距下一个北京业务日 00:00 的毫秒数（始终 > 0）。 */
    public static long millisUntilNextDay(long nowMillis) {
        return Math.max(1L, startOfNextDay(nowMillis) - nowMillis);
    }

    /** 两个时间戳是否落在同一个北京业务日。 */
    public static boolean isSameDay(long a, long b) {
        return todayKey(a).equals(todayKey(b));
    }

    /** 缓存里记录的日 key 是否已过期（含空 key 视为过期）。 */
    public static boolean isStale(String cachedDayKey, long nowMillis) {
        return cachedDayKey == null || cachedDayKey.trim().isEmpty()
                || !cachedDayKey.equals(todayKey(nowMillis));
    }

    /** 北京时间的小时（0-23），用于「00:00 后需要首刷」等判断与日志。 */
    public static int hourOfDay(long nowMillis) {
        ZonedDateTime time = Instant.ofEpochMilli(nowMillis).atZone(BUSINESS_TZ);
        return time.getHour();
    }
}
