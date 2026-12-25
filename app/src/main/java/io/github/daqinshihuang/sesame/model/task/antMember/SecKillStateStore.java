package io.github.daqinshihuang.sesame.model.task.antMember;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 秒杀状态持久化（P2 状态稳定性）。
 *
 * <p>现有 {@code secKillDeadIds} / {@code serverOffsetMs} / {@code secKillCacheHour} 全是进程内静态，
 * 宿主在整点前被杀、进程重建后全部丢失：上一轮已确认「抢光/下架」的商品又被空打一遍，
 * 校时结果归零导致「未校时」整轮打空。本类把跨轮有意义的状态序列化成一段紧凑文本，
 * 由调用方写入配置文件 / SharedPreferences（本类只处理纯数据，不碰 Android / IO）。
 *
 * <p>格式（管道分隔，避免引入 JSON 依赖）：
 * {@code hour|offsetMs|known|syncedAt|id1,id2,...}
 */
public final class SecKillStateStore {

    private static final String SEP = "\\|";
    private static final int FIELDS = 5;

    private SecKillStateStore() {
    }

    /** 可序列化的秒杀状态快照。 */
    public static final class State {
        public final int hour;
        public final long offsetMs;
        public final boolean known;
        public final long syncedAt;
        public final Set<String> deadIds;

        public State(int hour, long offsetMs, boolean known, long syncedAt, Set<String> deadIds) {
            this.hour = hour;
            this.offsetMs = offsetMs;
            this.known = known;
            this.syncedAt = syncedAt;
            this.deadIds = deadIds == null ? new LinkedHashSet<>() : new LinkedHashSet<>(deadIds);
        }
    }

    /** 序列化；deadIds 按插入顺序输出，空集合写为空串。 */
    public static String serialize(State state) {
        if (state == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        sb.append(state.hour).append('|')
                .append(state.offsetMs).append('|')
                .append(state.known ? 1 : 0).append('|')
                .append(state.syncedAt).append('|');
        boolean first = true;
        for (String id : state.deadIds) {
            if (id == null || id.isEmpty()) {
                continue;
            }
            if (!first) {
                sb.append(',');
            }
            sb.append(id.replace("|", "").replace(",", ""));
            first = false;
        }
        return sb.toString();
    }

    /** 反序列化；格式非法时返回 {@code null}，由调用方按「无状态」处理。 */
    public static State deserialize(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        String[] parts = raw.trim().split(SEP, -1);
        if (parts.length < FIELDS) {
            return null;
        }
        try {
            int hour = Integer.parseInt(parts[0].trim());
            long offset = Long.parseLong(parts[1].trim());
            boolean known = "1".equals(parts[2].trim());
            long syncedAt = Long.parseLong(parts[3].trim());
            Set<String> ids = new LinkedHashSet<>();
            String tail = parts[4];
            if (!tail.isEmpty()) {
                for (String id : tail.split(",")) {
                    if (!id.isEmpty()) {
                        ids.add(id);
                    }
                }
            }
            return new State(hour, offset, known, syncedAt, ids);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * 已保存状态是否适用于当前整点：换整点后「无货结论」不应延续，但校时结果在 TTL 内仍可复用。
     * 这里只判断整点是否一致；TTL 由 {@link ServerClockSync#expired(long, long)} 单独判断。
     */
    public static boolean sameHour(State state, int currentHour) {
        return state != null && state.hour == currentHour;
    }
}
