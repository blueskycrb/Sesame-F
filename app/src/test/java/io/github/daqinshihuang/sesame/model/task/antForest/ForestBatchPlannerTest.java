package io.github.daqinshihuang.sesame.model.task.antForest;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

/** 批量合并：窗口随档位、上限、排序、档位越界。 */
public class ForestBatchPlannerTest {

    @Test
    public void windowShrinksWithLevel() {
        assertEquals(500L, ForestBatchPlanner.mergeWindowMs(0));
        assertEquals(350L, ForestBatchPlanner.mergeWindowMs(1));
        assertEquals(200L, ForestBatchPlanner.mergeWindowMs(2));
        assertEquals(0L, ForestBatchPlanner.mergeWindowMs(3));
    }

    @Test
    public void capAlignsWithThrottle() {
        assertEquals(6, ForestBatchPlanner.batchCap(0));
        assertEquals(3, ForestBatchPlanner.batchCap(1));
        assertEquals(2, ForestBatchPlanner.batchCap(2));
        assertEquals(1, ForestBatchPlanner.batchCap(3));
    }

    @Test
    public void canMergeRespectsWindow() {
        assertTrue(ForestBatchPlanner.canMerge(1000L, 1200L, 0)); // 差 200 < 500
        assertFalse(ForestBatchPlanner.canMerge(1000L, 1600L, 0)); // 差 600 > 500
        assertFalse(ForestBatchPlanner.canMerge(1000L, 1200L, 3)); // L3 窗口 0，不合并
    }

    @Test
    public void selectBatchLimitsAndSorts() {
        List<Long> picked = ForestBatchPlanner.selectBatch(1000L,
                Arrays.asList(1100L, 1050L, 1400L, 900L, 1010L), 1); // cap=3, window=350
        // 1000+符合窗口: 1100,1050,1010,900(差100); 1400差400>350被排除
        // 排序后取前 cap-1=2 个其他的 + base
        assertEquals(3, picked.size());
        assertEquals(Long.valueOf(900L), picked.get(0));   // 先成熟
        assertEquals(Long.valueOf(1000L), picked.get(1));  // base 在中间
        assertEquals(Long.valueOf(1010L), picked.get(2));
    }

    @Test
    public void heavyLevelOnlyBase() {
        List<Long> picked = ForestBatchPlanner.selectBatch(1000L, Arrays.asList(1001L, 1002L), 3);
        assertEquals(1, picked.size());
        assertEquals(Long.valueOf(1000L), picked.get(0));
    }

    @Test
    public void outOfRangeLevelClamps() {
        assertEquals(ForestBatchPlanner.mergeWindowMs(0), ForestBatchPlanner.mergeWindowMs(-5));
        assertEquals(ForestBatchPlanner.mergeWindowMs(3), ForestBatchPlanner.mergeWindowMs(99));
    }
}
