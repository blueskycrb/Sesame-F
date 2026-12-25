package io.github.daqinshihuang.sesame.model.task.antMember;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class MemberSecKillTimesTest {

    @Test
    public void bothSwitchesProduceTwoHours() {
        assertEquals("10:00:00,20:00:00", MemberSecKillTimes.resolve(true, true, null));
        assertEquals("20:00:00", MemberSecKillTimes.resolve(false, true, ""));
        assertEquals("", MemberSecKillTimes.resolve(false, false, null));
    }

    @Test
    public void customTimeIsNormalizedAndAppended() {
        assertEquals("10:00:00,08:00:00,15:30:00",
                MemberSecKillTimes.resolve(true, false, "8,15:30"));
    }

    @Test
    public void duplicateTimeIsRemoved() {
        assertEquals("10:00:00,20:00:00",
                MemberSecKillTimes.resolve(true, true, "10:00:00, 20:00"));
    }

    @Test
    public void illegalTimeIsDropped() {
        assertEquals("10:00:00", MemberSecKillTimes.resolve(true, false, "25:00,abc"));
        assertEquals("", MemberSecKillTimes.normalize("25"));
        assertEquals("10:00:00", MemberSecKillTimes.normalize("10"));
    }

    @Test
    public void stockWindowAcceptsShorthand() {
        assertArrayEquals(new int[]{30, 180, 10}, MemberSecKillTimes.stockWindow(null));
        // 只填一个数字时当成「间隔秒」，前后沿用默认
        assertArrayEquals(new int[]{30, 180, 5}, MemberSecKillTimes.stockWindow("5"));
        assertArrayEquals(new int[]{1, 2, 3}, MemberSecKillTimes.stockWindow("1,2,1"));
        // 间隔不允许低于 3 秒，避免把 RPC 通道打满
        assertArrayEquals(new int[]{1, 1, 3}, MemberSecKillTimes.stockWindow("1,1,1"));
    }
}
