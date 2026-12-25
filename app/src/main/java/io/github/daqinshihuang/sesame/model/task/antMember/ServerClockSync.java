package io.github.daqinshihuang.sesame.model.task.antMember;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 服务端校时「多点采样 + TTL」（P1 校时稳定性）。
 *
 * <p>现有 {@code AntMemberExchange.calibrateServerClock} 只发一次轻量 RPC，用
 * {@code offset = serverTime - (t0+t1)/2} 估算偏差。单点采样的问题：
 * <ul>
 *   <li>恰好赶上网络抖动时 RTT 很大，RTT/2 的误差直接变成整点打空；</li>
 *   <li>校时结果永久有效，进程长时间运行后手机被 NTP 校正 / 用户手动改时间，offset 早已失真；</li>
 *   <li>一次解析到错误字段（如把秒当毫秒）就直接污染全程。</li>
 * </ul>
 * 本类把校时算法抽成纯逻辑：多次采样、按 RTT 择优、取中位数，并对结果设置 TTL。
 * 调用方只负责把 RPC 往返的 {@code (t0, serverTime, t1)} 喂进来，本类不依赖 Android / RPC。
 */
public final class ServerClockSync {

    /** 参与中位数计算的最多样本数：RTT 最小的前 N 个。 */
    public static final int MAX_SAMPLES = 5;
    /** 校时结果有效期；超过需重新采样，避免陈旧 offset 伤害整点。 */
    public static final long TTL_MS = 60_000L;
    /** 偏差绝对值上限，超过视为解析到错误字段，整批作废。 */
    public static final long MAX_ABS_OFFSET_MS = 120_000L;

    private ServerClockSync() {
    }

    /** 一次校时采样：本地发出时刻、响应里的服务端时刻、本地收到时刻。 */
    public static final class Sample {
        public final long t0;
        public final long serverTime;
        public final long t1;

        public Sample(long t0, long serverTime, long t1) {
            this.t0 = t0;
            this.serverTime = serverTime;
            this.t1 = t1;
        }

        /** 服务端 - 本机（按往返中点估算）。 */
        public long offset() {
            return serverTime - (t0 + t1) / 2L;
        }

        /** 往返耗时；越小越可信。 */
        public long rtt() {
            return t1 - t0;
        }

        /** 样本是否可用于计算：RTT 非负且偏差在合理范围。 */
        public boolean valid() {
            return t1 >= t0 && Math.abs(offset()) <= MAX_ABS_OFFSET_MS;
        }
    }

    /**
     * 从一批样本里计算可信 offset：
     * 先丢弃无效样本，再按 RTT 升序取前 {@link #MAX_SAMPLES} 个，最后取 offset 中位数。
     *
     * @return 偏差毫秒；没有有效样本时返回 {@link Long#MIN_VALUE}（表示「未校时」）
     */
    public static long medianOffset(List<Sample> samples) {
        if (samples == null || samples.isEmpty()) {
            return Long.MIN_VALUE;
        }
        List<Sample> valid = new ArrayList<>();
        for (Sample s : samples) {
            if (s != null && s.valid()) {
                valid.add(s);
            }
        }
        if (valid.isEmpty()) {
            return Long.MIN_VALUE;
        }
        valid.sort(Comparator.comparingLong(Sample::rtt));
        int n = Math.min(MAX_SAMPLES, valid.size());
        long[] offsets = new long[n];
        for (int i = 0; i < n; i++) {
            offsets[i] = valid.get(i).offset();
        }
        java.util.Arrays.sort(offsets);
        if ((n & 1) == 1) {
            return offsets[n / 2];
        }
        // 偶数个样本取中间两个的平均，注意先相加再除避免long溢出精度丢失
        return (offsets[n / 2 - 1] + offsets[n / 2]) / 2L;
    }

    /** 校时结果是否已过期（或从未校时）。 */
    public static boolean expired(long syncedAt, long nowMillis) {
        return syncedAt <= 0L || nowMillis - syncedAt >= TTL_MS;
    }

    /**
     * 把「本机时刻」换算为「服务端时刻」：offset 可信且未过期时才叠加，否则原样返回。
     * 与现有 {@code fireLocal = execTime - offset} 方向相反，此处用于「读服务端时间」。
     */
    public static long serverNow(long localMillis, long offsetMs, boolean known, long syncedAt) {
        if (!known || offsetMs == Long.MIN_VALUE || expired(syncedAt, localMillis)) {
            return localMillis;
        }
        return localMillis + offsetMs;
    }

    /**
     * 把「服务端目标时刻」换算为「本机应触发时刻」：与 {@link #serverNow} 互逆。
     * 秒杀自旋对齐用这个，保证请求落在服务端整点。
     */
    public static long localFireMillis(long serverTargetMillis, long offsetMs, boolean known, long syncedAt) {
        if (!known || offsetMs == Long.MIN_VALUE || expired(syncedAt, System.currentTimeMillis())) {
            return serverTargetMillis;
        }
        return serverTargetMillis - offsetMs;
    }
}
