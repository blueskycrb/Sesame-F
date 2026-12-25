package io.github.daqinshihuang.sesame.model.task.antForest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ForestCollectPolicyTest {

    @Test
    public void skipCollectCombinesAllGuards() {
        assertFalse(ForestCollectPolicy.shouldSkipCollect(false, false, false));
        assertTrue(ForestCollectPolicy.shouldSkipCollect(true, false, false));
        assertTrue(ForestCollectPolicy.shouldSkipCollect(false, true, false));
        assertTrue(ForestCollectPolicy.shouldSkipCollect(false, false, true));
    }

    @Test
    public void serverTimeMustBePositive() {
        assertFalse(ForestCollectPolicy.isUsableServerTime(0));
        assertFalse(ForestCollectPolicy.isUsableServerTime(-1));
        assertTrue(ForestCollectPolicy.isUsableServerTime(1));
    }

    @Test
    public void collectStatusWhitelist() {
        assertTrue(ForestCollectPolicy.isKnownCollectStatus("AVAILABLE"));
        assertTrue(ForestCollectPolicy.isKnownCollectStatus("waiting"));
        assertTrue(ForestCollectPolicy.isKnownCollectStatus("INSUFFICIENT"));
        assertTrue(ForestCollectPolicy.isKnownCollectStatus("ROBBED"));
        assertFalse(ForestCollectPolicy.isKnownCollectStatus("UNKNOWN"));
        assertFalse(ForestCollectPolicy.isKnownCollectStatus(null));
    }

    @Test
    public void batchSizeClamped() {
        assertEquals(1, ForestCollectPolicy.clampBatchSize(0));
        assertEquals(1, ForestCollectPolicy.clampBatchSize(-3));
        assertEquals(3, ForestCollectPolicy.clampBatchSize(3));
        assertEquals(6, ForestCollectPolicy.clampBatchSize(6));
        assertEquals(ForestCollectPolicy.MAX_BATCH_SIZE, ForestCollectPolicy.clampBatchSize(99));
    }

    @Test
    public void robRoundCap() {
        assertTrue(ForestCollectPolicy.canRobAgain(null));
        assertTrue(ForestCollectPolicy.canRobAgain(0));
        assertTrue(ForestCollectPolicy.canRobAgain(3));
        assertFalse(ForestCollectPolicy.canRobAgain(4));
        assertFalse(ForestCollectPolicy.canRobAgain(5));
    }
}
