package io.github.daqinshihuang.sesame.util;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TimeZone;
import java.util.concurrent.ConcurrentHashMap;

import io.github.daqinshihuang.sesame.util.idMap.UserIdMap;

/**
 * 今日执行台账：记录模块状态、耗时以及本次启动以来的结构化业务明细。
 *
 * <p>实际累计只接受服务端已确认的结果；预计、待支付和失败仅保留明细，
 * 不进入实际累计，避免把请求参数或页面预报当成已经发生的消耗。
 */
public final class TodayLedger {

    public static final String RUNNING = "running";
    public static final String DONE = "done";
    public static final String FAILED = "failed";
    public static final String CANCELLED = "cancelled";
    public static final String SKIPPED = "skipped";

    public static final String ACTUAL = "actual";
    public static final String ESTIMATE = "estimate";
    public static final String PENDING = "pending";

    /** 每模块只保留最近明细，累计值不受这个上限影响。 */
    private static final int MAX_DETAILS = 30;
    private static final Map<String, Entry> ENTRIES = new ConcurrentHashMap<>();
    private static final ThreadLocal<Entry> CURRENT = new ThreadLocal<>();
    private static volatile String dayKey = "";

    private TodayLedger() {
    }

    /** 一条已脱敏的展示明细，数值含义由 kind 明确区分。 */
    public static final class Detail {
        public final String kind;
        public final String text;

        Detail(String kind, String text) {
            this.kind = kind;
            this.text = text;
        }
    }

    /** 某项实际结果的当日累计。 */
    public static final class Total {
        public final String label;
        public final String unit;
        public long value;

        Total(String label, long value, String unit) {
            this.label = label;
            this.value = value;
            this.unit = unit;
        }

        Total(Total other) {
            this(other.label, other.value, other.unit);
        }
    }

    /** 单个模块的台账；snapshot 返回深拷贝，页面读取时不会看到写了一半的集合。 */
    public static final class Entry {
        public final String module;
        public final String uid;
        public volatile String state;
        public volatile long at;
        public volatile long costMs;
        public volatile String reason;
        public volatile int actions = -1;
        public volatile boolean unresolved;
        public final List<Detail> details = new ArrayList<>();
        public final Map<String, Total> totals = new LinkedHashMap<>();
        public final Map<String, String> snapshots = new LinkedHashMap<>();

        Entry(String module, String uid) {
            this.module = module;
            this.uid = uid == null ? "" : uid;
            this.state = RUNNING;
            this.at = System.currentTimeMillis();
            this.reason = "";
        }

        Entry(Entry other) {
            this.module = other.module;
            this.uid = other.uid;
            this.state = other.state;
            this.at = other.at;
            this.costMs = other.costMs;
            this.reason = other.reason;
            this.actions = other.actions;
            this.unresolved = other.unresolved;
            synchronized (other) {
                this.details.addAll(other.details);
                for (Total total : other.totals.values()) {
                    this.totals.put(total.label, new Total(total));
                }
                this.snapshots.putAll(other.snapshots);
            }
        }

        synchronized void inherit(Entry previous) {
            details.addAll(previous.details);
            for (Total total : previous.totals.values()) {
                totals.put(total.label, new Total(total));
            }
            snapshots.putAll(previous.snapshots);
        }

        synchronized void addActual(String label, long value, String unit, String text) {
            Total total = totals.get(label);
            if (total == null) {
                total = new Total(label, 0L, unit == null ? "" : unit);
                totals.put(label, total);
            }
            total.value += value;
            addDetail(ACTUAL, text);
        }

        synchronized void addDetail(String kind, String text) {
            if (text == null || text.isEmpty()) {
                return;
            }
            details.add(new Detail(kind, text));
            if (details.size() > MAX_DETAILS) {
                details.remove(0);
            }
        }

        synchronized void putSnapshot(String label, String value) {
            if (label == null || label.isEmpty() || value == null || value.isEmpty()) {
                return;
            }
            // 同名快照覆盖并移到最后，页面优先展示最新状态。
            snapshots.remove(label);
            snapshots.put(label, value);
        }
    }

    /** 线程绑定句柄，close 只恢复上层绑定，不清空嵌套任务的台账。 */
    public static final class Scope implements AutoCloseable {
        private final Entry previous;
        private boolean closed;

        private Scope(Entry previous) {
            this.previous = previous;
        }

        @Override
        public void close() {
            if (closed) {
                return;
            }
            closed = true;
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }

    public static Entry start(String module) {
        if (module == null || module.isEmpty()) {
            return null;
        }
        rollIfNewDay();
        String uid = UserIdMap.getCurrentUid();
        Entry previous = ENTRIES.get(module);
        Entry entry = new Entry(module, uid);
        if (previous != null && Objects.equals(previous.uid, entry.uid)) {
            entry.inherit(previous);
        }
        ENTRIES.put(module, entry);
        return entry;
    }

    /** 把后续 actual/detail/snapshot 写入指定模块的这一轮，供子线程使用。 */
    public static Scope bind(Entry entry) {
        Entry previous = CURRENT.get();
        if (entry == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(entry);
        }
        return new Scope(previous);
    }

    /** 当前绑定的台账，供手工创建工作线程在创建时捕获。 */
    public static Entry current() {
        return CURRENT.get();
    }

    public static void actual(String label, long value, String unit, String text) {
        Entry entry = CURRENT.get();
        if (entry != null && label != null && !label.isEmpty()) {
            entry.addActual(label, value, unit, text);
        }
    }

    public static void detail(String kind, String text) {
        Entry entry = CURRENT.get();
        if (entry != null) {
            entry.addDetail(kind, text);
        }
    }

    public static void estimate(String text) {
        detail(ESTIMATE, text);
    }

    public static void pending(String text) {
        detail(PENDING, text);
    }

    public static void failure(String text) {
        detail(FAILED, text);
    }

    public static void snapshot(String label, String value) {
        Entry entry = CURRENT.get();
        if (entry != null) {
            entry.putSnapshot(label, value);
        }
    }

    public static void finish(String module, String state, long costMs, String reason) {
        finish(module, state, costMs, reason, -1, false);
    }

    public static void finish(String module, String state, long costMs, String reason,
                              int actions, boolean unresolved) {
        Entry entry = CURRENT.get();
        if (entry == null || !Objects.equals(module, entry.module)) {
            entry = ENTRIES.get(module);
        }
        finish(entry, state, costMs, reason, actions, unresolved);
    }

    public static void finish(Entry entry, String state, long costMs, String reason) {
        finish(entry, state, costMs, reason, -1, false);
    }

    /** 结束指定一轮，避免旧线程收尾误改同模块的新一轮状态。 */
    public static void finish(Entry entry, String state, long costMs, String reason,
                              int actions, boolean unresolved) {
        if (entry == null) {
            return;
        }
        rollIfNewDay();
        entry.state = state;
        entry.at = System.currentTimeMillis();
        entry.costMs = Math.max(0L, costMs);
        entry.reason = reason == null ? "" : reason;
        entry.actions = actions;
        entry.unresolved = unresolved;
    }

    /** 已经跑过的模块不因下一轮不满足条件而倒回「未执行」。 */
    public static void skip(String module, String reason) {
        if (module == null || module.isEmpty()) {
            return;
        }
        rollIfNewDay();
        String uid = UserIdMap.getCurrentUid();
        uid = uid == null ? "" : uid;
        Entry existing = ENTRIES.get(module);
        if (existing != null && uid.equals(existing.uid) && !SKIPPED.equals(existing.state)) {
            return;
        }
        Entry entry = new Entry(module, uid);
        entry.state = SKIPPED;
        entry.reason = reason == null ? "" : reason;
        ENTRIES.put(module, entry);
    }

    /** 今日深拷贝快照：按状态变化时间倒序。 */
    public static List<Entry> snapshot() {
        rollIfNewDay();
        List<Entry> list = new ArrayList<>();
        for (Entry entry : ENTRIES.values()) {
            list.add(new Entry(entry));
        }
        list.sort((a, b) -> Long.compare(b.at, a.at));
        return list;
    }

    private static void rollIfNewDay() {
        SimpleDateFormat shanghai = new SimpleDateFormat("yyyyMMdd", Locale.ROOT);
        shanghai.setTimeZone(TimeZone.getTimeZone("Asia/Shanghai"));
        String today = shanghai.format(new Date());
        if (!today.equals(dayKey)) {
            ENTRIES.clear();
            CURRENT.remove();
            dayKey = today;
        }
    }
}
