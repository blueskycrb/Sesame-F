package io.github.daqinshihuang.sesame.model.normal.answerAI;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 「AI答」（answerAI）业务时钟：固定北京时间（Asia/Shanghai）的日界与时间窗口判定。
 *
 * <p>现状问题（answerAI/ 模块）：
 * <ul>
 *   <li>没有统一的时间口径：{@code TokenConfig.getAnswer} 以本机默认时区的「当天 0 点」
 *       拼 key（{@code TimeUtil.getToday()}），题库按日过期在改时区/跨零点附近会错位；</li>
 *   <li>新增的答案缓存 TTL、每日 AI 调用配额、失败熔断冷却都需要同一套「毫秒时间戳 +
 *       业务日」计算，散落在各处的 {@code System.currentTimeMillis()} 难以测试；</li>
 *   <li>跨天清空缓存/配额与冷却窗口都没有显式方法，容易被写成「距上次 24 小时」。</li>
 * </ul>
 *
 * <p>本类只做纯计算：所有方法显式接收毫秒时间戳，不读默认时区、不读系统时钟，
 * 纯逻辑，无 Android / Xposed 依赖。
 */
public final class AnswerAIClock {

    /** 业务时区：与支付宝答题/芝麻粒的每日重置口径一致。 */
    public static final ZoneId BUSINESS_TZ = ZoneId.of("Asia/Shanghai");

    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private AnswerAIClock() {
    }

    /** 北京业务日 key：{@code yyyy-MM-dd}。 */
    public static String todayKey(long nowMillis) {
        return Instant.ofEpochMilli(nowMillis).atZone(BUSINESS_TZ).format(DAY_FORMAT);
    }

    /** 带业务日后缀的 key：{@code tag@yyyy-MM-dd}，跨天自然失效。 */
    public static String dayScoped(String tag, long nowMillis) {
        String t = tag == null ? "" : tag.trim();
        return t + "@" + todayKey(nowMillis);
    }

    /** 当日北京时间 00:00:00.000 的毫秒时间戳。 */
    public static long startOfDay(long nowMillis) {
        ZonedDateTime day = Instant.ofEpochMilli(nowMillis).atZone(BUSINESS_TZ)
                .toLocalDate().atStartOfDay(BUSINESS_TZ);
        return day.toInstant().toEpochMilli();
    }

    /** 距下一个北京业务日 00:00 的毫秒数（始终 > 0）。 */
    public static long millisUntilNextDay(long nowMillis) {
        long next = startOfDay(nowMillis) + 24L * 60L * 60L * 1000L;
        return Math.max(1L, next - nowMillis);
    }

    /** 两个时间戳是否落在同一个北京业务日。 */
    public static boolean isSameDay(long a, long b) {
        return todayKey(a).equals(todayKey(b));
    }

    /** 是否已过期：{@code now >= expiresAt}。 */
    public static boolean isExpired(long expiresAt, long nowMillis) {
        return nowMillis >= expiresAt;
    }

    /** 由当前时间与 TTL 计算过期时间戳；TTL 负值按 0 处理。 */
    public static long expiresAt(long nowMillis, long ttlMillis) {
        return nowMillis + Math.max(0L, ttlMillis);
    }
}
