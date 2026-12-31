package io.github.daqinshihuang.sesame.util;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.ConcurrentHashMap;

import io.github.daqinshihuang.sesame.util.idMap.UserIdMap;

/**
 * 模块耗时与失败率统计（按北京业务日、进程内累计）。
 *
 * <p>数据来源全部是既有事件，不新增任何请求或线程：
 * <ul>
 *   <li>{@link #record} 由 {@code ModelTask} 在模块收尾时调用，记录轮数、结果与净耗时；</li>
 *   <li>{@link #noteRestricted} 由 {@code TaskCommon.markModuleRestricted} 调用；</li>
 *   <li>{@link #noteRiskControl} 由 {@code TaskCommon.noteRiskControl} 调用（命中风控/1009）。</li>
 * </ul>
 *
 * <p>与 {@link TodayLedger} 的分工：台账只保留每个模块**最近一轮**，供页面看现状；
 * 这里累计**当日每一轮**，用来回答「哪个模块最慢、失败/受限/风控多少次」。
 * 统计只在内存里，跨天自动清零，不落盘——避免为一行日志多写一个文件。
 */
public final class ModuleStats {

    /** 日志与页面只列最慢的若干个，避免一屏几十行 */
    private static final int TOP_LIMIT = 3;

    private static final Map<String, Stat> STATS = new ConcurrentHashMap<>();

    private static final ThreadLocal<SimpleDateFormat> DAY_FORMAT =
            ThreadLocal.withInitial(() -> {
                SimpleDateFormat format = new SimpleDateFormat("yyyyMMdd", Locale.ROOT);
                format.setTimeZone(TimeZone.getTimeZone("Asia/Shanghai"));
                return format;
            });

    private static volatile String dayKey = "";

    private ModuleStats() {
    }

    /** 单个模块当日累计；对外只读，快照返回深拷贝。 */
    public static final class Stat {
        public final String module;
        /** 统计归属账号：切号后不会把另一个账号的耗时混进来 */
        public final String uid;
        /** 执行轮数 */
        public int runs;
        public int done;
        /** 抛出未知错误结束的轮数 */
        public int failed;
        /** 中断/限停结束的轮数 */
        public int cancelled;
        /** 命中「暂时无法使用X」的轮次数 */
        public int restricted;
        /** 命中风控(1009/验证)的次数 */
        public int risk;
        /** 仅完成轮计入的净耗时累计 */
        public long totalMs;
        /** 单轮净耗时最大值 */
        public long maxMs;

        Stat(String uid, String module) {
            this.uid = uid;
            this.module = module;
        }

        Stat(Stat other) {
            this.module = other.module;
            this.uid = other.uid;
            this.runs = other.runs;
            this.done = other.done;
            this.failed = other.failed;
            this.cancelled = other.cancelled;
            this.restricted = other.restricted;
            this.risk = other.risk;
            this.totalMs = other.totalMs;
            this.maxMs = other.maxMs;
        }

        /** 平均每轮净耗时；没跑过返回 0 */
        public long avgMs() {
            return runs <= 0 ? 0L : totalMs / runs;
        }

        /** 失败率（含中断），单位千分比：页面与日志都按整数比较，避免浮点误差 */
        public int failPermille() {
            return runs <= 0 ? 0 : (failed + cancelled) * 1000 / runs;
        }
    }

    /** 记录一轮模块执行；state 取 {@link TodayLedger} 的状态常量。 */
    public static synchronized void record(String module, String state, long costMs) {
        if (module == null || module.isEmpty()) {
            return;
        }
        rollIfNewDay();
        Stat stat = statOf(module);
        stat.runs++;
        long cost = Math.max(0L, costMs);
        if (TodayLedger.FAILED.equals(state)) {
            stat.failed++;
        } else if (TodayLedger.CANCELLED.equals(state)) {
            stat.cancelled++;
        } else if (TodayLedger.DONE.equals(state)) {
            stat.done++;
            stat.totalMs += cost;
            stat.maxMs = Math.max(stat.maxMs, cost);
        }
    }

    /** 记录一次模块受限（「暂时无法使用X」）。 */
    public static synchronized void noteRestricted(String module) {
        if (module == null || module.isEmpty()) {
            return;
        }
        rollIfNewDay();
        statOf(module).restricted++;
    }

    /** 记录一次风控命中（1009/验证）。 */
    public static synchronized void noteRiskControl(String module) {
        if (module == null || module.isEmpty()) {
            return;
        }
        rollIfNewDay();
        statOf(module).risk++;
    }

    /** 当日快照：只含当前账号，按累计耗时倒序，耗时相同按模块名稳定排序。 */
    public static synchronized List<Stat> snapshot() {
        rollIfNewDay();
        String uid = currentUid();
        List<Stat> list = new ArrayList<>(STATS.size());
        for (Stat stat : STATS.values()) {
            // 账号已就绪时只展示本账号的累计；uid 未就绪的单账号环境照旧全部展示
            if (!uid.isEmpty() && !uid.equals(stat.uid)) {
                continue;
            }
            list.add(new Stat(stat));
        }
        list.sort((a, b) -> {
            int byCost = Long.compare(b.totalMs, a.totalMs);
            return byCost != 0 ? byCost : a.module.compareTo(b.module);
        });
        return list;
    }

    /**
     * 一行整轮复盘：耗时 TOP + 失败/受限/风控合计。
     * <p>没有跑过任何模块时返回空串，调用方据此决定是否写日志。
     */
    public static synchronized String roundSummary() {
        List<Stat> list = snapshot();
        StringBuilder line = new StringBuilder("⏱️本轮耗时TOP：");
        int shown = 0;
        for (Stat stat : list) {
            if (stat.runs <= 0) {
                continue;
            }
            if (shown > 0) {
                line.append("｜");
            }
            line.append(stat.module).append(stat.runs).append('轮').append(formatCost(stat.totalMs));
            if (++shown >= TOP_LIMIT) {
                break;
            }
        }
        if (shown == 0) {
            return "";
        }
        int failed = 0;
        int restricted = 0;
        int risk = 0;
        for (Stat stat : list) {
            failed += stat.failed + stat.cancelled;
            restricted += stat.restricted;
            risk += stat.risk;
        }
        line.append("；失败").append(failed)
                .append(" 受限").append(restricted)
                .append(" 1009×").append(risk);
        return line.toString();
    }

    /** 整轮结束后写一行汇总；只在有数据时写，避免空轮刷日志。 */
    public static void logRoundSummary() {
        String line = roundSummary();
        if (!line.isEmpty()) {
            Log.record(line);
        }
    }

    /** 单测清场：只清统计，不动日期判定。 */
    static synchronized void resetForTest() {
        STATS.clear();
    }

    private static void rollIfNewDay() {
        String today = DAY_FORMAT.get().format(new Date());
        if (!today.equals(dayKey)) {
            STATS.clear();
            dayKey = today;
        }
    }

    /** 当前账号的统计槽位；uid 未就绪时用空串，与单账号时期的默认路径同义。 */
    private static Stat statOf(String module) {
        String uid = currentUid();
        return STATS.computeIfAbsent(uid + "|" + module, key -> new Stat(uid, module));
    }

    private static String currentUid() {
        String uid = UserIdMap.getCurrentUid();
        return uid == null ? "" : uid;
    }

    /** 与模块收尾日志同一格式：不足 1 分钟按 0.1 秒，满 1 分钟按「X分Y秒」。 */
    private static String formatCost(long millis) {
        long tenths = Math.max(0L, millis) / 100L;
        long seconds = tenths / 10L;
        long decimal = tenths % 10L;
        if (seconds < 60L) {
            return decimal == 0L ? seconds + "秒" : seconds + "." + decimal + "秒";
        }
        return (seconds / 60L) + "分" + (seconds % 60L) + "秒";
    }
}
