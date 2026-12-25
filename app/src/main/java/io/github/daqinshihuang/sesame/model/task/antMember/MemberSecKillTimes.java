package io.github.daqinshihuang.sesame.model.task.antMember;

import java.util.LinkedHashSet;
import java.util.Locale;

/**
 * 整点秒杀的纯配置规则：把「10 点 / 20 点开关 + 自定义时间」合成实际时间点，
 * 并解析库存刷新区间。
 *
 * <p>配置页只让用户勾两个整点开关，绝大多数人不需要理解 {@code HH:mm:ss} 的写法；
 * 需要抢 8 点、15 点这类活动时再填自定义时间点。规则集中在这里，
 * 宿主进程和模块 App（唤醒闹钟）用同一套解析，避免两边算出来的时间不一样。
 */
public final class MemberSecKillTimes {

    private MemberSecKillTimes() {
    }

    public static final String TEN = "10:00:00";
    public static final String TWENTY = "20:00:00";

    /** 默认库存刷新区间：整点前 30 秒 ~ 整点后 180 秒，每 10 秒一次。 */
    public static final int DEFAULT_BEFORE_SEC = 30;
    public static final int DEFAULT_AFTER_SEC = 180;
    public static final int DEFAULT_INTERVAL_SEC = 10;
    /** 刷新太密只会把 RPC 通道塞满并触发风控。 */
    public static final int MIN_INTERVAL_SEC = 3;

    /**
     * 合成实际秒杀时间点：两个整点开关 + 自定义时间（可空）。
     * 非法项丢弃、重复项去重，并保持「10 点 → 20 点 → 自定义」的顺序。
     *
     * @return 形如 {@code 10:00:00,20:00:00}；都没开启时返回空串
     */
    public static String resolve(boolean ten, boolean twenty, String custom) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        if (ten) {
            set.add(TEN);
        }
        if (twenty) {
            set.add(TWENTY);
        }
        if (custom != null) {
            for (String part : custom.split("[,，;；]")) {
                String time = normalize(part);
                if (!time.isEmpty()) {
                    set.add(time);
                }
            }
        }
        return String.join(",", set);
    }

    /** 单个时间点规整：支持 {@code 10}、{@code 10:00}、{@code 10:00:00}；非法返回空串。 */
    public static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        String text = raw.trim();
        if (text.isEmpty()) {
            return "";
        }
        String[] bits = text.split(":");
        int hour = parseInt(bits[0], -1);
        int minute = bits.length > 1 ? parseInt(bits[1], -1) : 0;
        int second = bits.length > 2 ? parseInt(bits[2], -1) : 0;
        if (hour < 0 || hour > 23 || minute < 0 || minute > 59 || second < 0 || second > 59) {
            return "";
        }
        return String.format(Locale.ROOT, "%02d:%02d:%02d", hour, minute, second);
    }

    /**
     * 解析库存刷新区间，兼容三种写法：
     * <ul>
     *   <li>{@code 30,180,10}：前秒、后秒、间隔秒</li>
     *   <li>{@code 10}：只填间隔秒，前后沿用默认值</li>
     *   <li>留空：全部默认</li>
     * </ul>
     *
     * @return {前秒, 后秒, 间隔秒}，间隔不小于 {@link #MIN_INTERVAL_SEC}
     */
    public static int[] stockWindow(String raw) {
        int before = DEFAULT_BEFORE_SEC;
        int after = DEFAULT_AFTER_SEC;
        int interval = DEFAULT_INTERVAL_SEC;
        if (raw != null && !raw.trim().isEmpty()) {
            String[] parts = raw.split("[,，;；]");
            if (parts.length == 1) {
                int value = parseInt(parts[0], -1);
                if (value > 0) {
                    interval = value;
                }
            } else {
                int b = parseInt(parts[0], -1);
                if (b > 0) {
                    before = b;
                }
                int a = parseInt(parts[1], -1);
                if (a > 0) {
                    after = a;
                }
                if (parts.length > 2) {
                    int i = parseInt(parts[2], -1);
                    if (i > 0) {
                        interval = i;
                    }
                }
            }
        }
        return new int[]{before, after, Math.max(MIN_INTERVAL_SEC, interval)};
    }

    private static int parseInt(String raw, int def) {
        if (raw == null) {
            return def;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
