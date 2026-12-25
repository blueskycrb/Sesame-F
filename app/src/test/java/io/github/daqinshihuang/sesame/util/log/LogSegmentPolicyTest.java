package io.github.daqinshihuang.sesame.util.log;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class LogSegmentPolicyTest {

    @Test public void probeThrottle() {
        assertTrue(LogSegmentPolicy.probeDue(1000, 0));
        assertFalse(LogSegmentPolicy.probeDue(1000, 900));
        assertFalse(LogSegmentPolicy.probeDue(2999, 1000));
        assertTrue(LogSegmentPolicy.probeDue(3000, 1000));
        // 时钟回拨按到期处理，避免再也不探测
        assertTrue(LogSegmentPolicy.probeDue(500, 1000));
    }

    @Test public void rollConditions() {
        assertFalse(LogSegmentPolicy.sizeRoll(LogSegmentPolicy.SEGMENT_MAX_BYTES - 1));
        assertTrue(LogSegmentPolicy.sizeRoll(LogSegmentPolicy.SEGMENT_MAX_BYTES));
        assertTrue(LogSegmentPolicy.sizeRoll(LogSegmentPolicy.SEGMENT_MAX_BYTES + 1));

        long start = 1_000_000L;
        assertFalse(LogSegmentPolicy.timeRoll(start, start + LogSegmentPolicy.SEGMENT_ROLL_MS - 1));
        assertTrue(LogSegmentPolicy.timeRoll(start, start + LogSegmentPolicy.SEGMENT_ROLL_MS));
    }

    @Test public void rollStartIsStrictlyIncreasing() {
        assertEquals(5000, LogSegmentPolicy.rollStart(false, 0, 5000));
        assertEquals(5001, LogSegmentPolicy.rollStart(true, 5000, 5000));
        assertEquals(6000, LogSegmentPolicy.rollStart(true, 5000, 6000));
        assertEquals(6001, LogSegmentPolicy.rollStart(true, 6000, 5000));
    }

    @Test public void adoptConditions() {
        assertTrue(LogSegmentPolicy.canAdopt(0, 0));
        assertTrue(LogSegmentPolicy.canAdopt(LogSegmentPolicy.SEGMENT_MAX_BYTES - 1,
                LogSegmentPolicy.ADOPT_MAX_AGE_MS - 1));
        assertFalse(LogSegmentPolicy.canAdopt(LogSegmentPolicy.SEGMENT_MAX_BYTES, 0));
        assertFalse(LogSegmentPolicy.canAdopt(0, LogSegmentPolicy.ADOPT_MAX_AGE_MS));
    }
}
