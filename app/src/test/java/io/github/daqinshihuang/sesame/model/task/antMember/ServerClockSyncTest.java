package io.github.daqinshihuang.sesame.model.task.antMember;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

/** 多点校时：中位数、RTT 择优、异常样本过滤、TTL。 */
public class ServerClockSyncTest {

    private static ServerClockSync.Sample sample(long t0, long server, long t1) {
        return new ServerClockSync.Sample(t0, server, t1);
    }

    @Test
    public void offsetUsesMidpoint() {
        // t0=0,t1=100 -> 中点 50；server=1050 -> offset=1000；rtt=100
        ServerClockSync.Sample s = sample(0, 1050, 100);
        assertEquals(1000L, s.offset());
        assertEquals(100L, s.rtt());
        assertTrue(s.valid());
    }

    @Test
    public void medianRejectsOutlier() {
        // 三个正常 offset≈1000，一个异常 offset≈100000（超 120s? 100000<120000 仍有效，用更大值）
        List<ServerClockSync.Sample> xs = Arrays.asList(
                sample(0, 1000, 100),      // offset 950, rtt 100
                sample(0, 1020, 100),      // offset 970, rtt 100
                sample(0, 1040, 100),      // offset 990, rtt 100
                sample(0, 500000, 100)     // offset 499950 -> 无效
        );
        long off = ServerClockSync.medianOffset(xs);
        // 只剩 3 个有效样本，中位数 = 970
        assertEquals(970L, off);
    }

    @Test
    public void prefersLowerRttSamples() {
        // 6 个样本，RTT 最小 5 个 offset 都是 500，RTT 大的 offset 是 9999
        List<ServerClockSync.Sample> xs = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            xs.add(sample(0, 500 + i * 100, 100)); // offset≈450..850, rtt=100
        }
        xs.add(sample(0, 9999, 9000)); // offset≈5499, rtt=9000 -> RTT 大，被排除
        long off = ServerClockSync.medianOffset(xs);
        assertTrue("应取低 RTT 样本，offset 应远小于 5000，实际=" + off, off < 2000);
    }

    @Test
    public void allInvalidReturnsSentinel() {
        List<ServerClockSync.Sample> xs = Arrays.asList(
                sample(0, 500000, 100),   // offset 超 120s
                sample(1000, 1050, 50)    // t1<t0，rtt 为负
        );
        assertEquals(Long.MIN_VALUE, ServerClockSync.medianOffset(xs));
        assertEquals(Long.MIN_VALUE, ServerClockSync.medianOffset(null));
        assertEquals(Long.MIN_VALUE, ServerClockSync.medianOffset(new ArrayList<>()));
    }

    @Test
    public void evenCountAveragesMiddle() {
        List<ServerClockSync.Sample> xs = Arrays.asList(
                sample(0, 1000, 100),  // 950
                sample(0, 1100, 100)   // 1050
        );
        assertEquals(1000L, ServerClockSync.medianOffset(xs));
    }

    @Test
    public void ttlExpires() {
        long now = 1_000_000L;
        assertTrue(ServerClockSync.expired(0L, now));
        assertFalse(ServerClockSync.expired(now - 1000L, now));
        assertTrue(ServerClockSync.expired(now - ServerClockSync.TTL_MS, now));
    }

    @Test
    public void serverNowAndLocalFireAreInverse() {
        long syncedAt = System.currentTimeMillis();
        long local = syncedAt + 500L;
        long server = ServerClockSync.serverNow(local, 3000L, true, syncedAt);
        assertEquals(local + 3000L, server);
        long fire = ServerClockSync.localFireMillis(server, 3000L, true, syncedAt);
        assertEquals(server - 3000L, fire);
    }

    @Test
    public void unknownOrExpiredDoesNotShift() {
        long syncedAt = System.currentTimeMillis();
        long local = syncedAt + 500L;
        assertEquals(local, ServerClockSync.serverNow(local, 3000L, false, syncedAt));
        assertEquals(local, ServerClockSync.serverNow(local, 3000L, true, syncedAt - ServerClockSync.TTL_MS));
    }
}
