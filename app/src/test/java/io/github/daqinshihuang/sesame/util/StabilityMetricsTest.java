package io.github.daqinshihuang.sesame.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** STEP 8.12 / 8.13：崩溃率与计数逻辑测试（JVM 可直接运行）。 */
public class StabilityMetricsTest {

    @Test
    public void crashRateHandlesZeroBoot() {
        assertEquals(0d, StabilityMetrics.crashRate(0, 5), 0.0001);
    }

    @Test
    public void crashRateComputesRatio() {
        assertEquals(0.25d, StabilityMetrics.crashRate(20, 5), 0.0001);
        assertEquals(1d, StabilityMetrics.crashRate(1, 1), 0.0001);
    }

    @Test
    public void countersAccumulate() {
        StabilityMetrics.resetForTest();
        StabilityMetrics.onBoot();
        StabilityMetrics.onBoot();
        StabilityMetrics.onCrash("v=3.7.5|alipay=12.12.50");
        StabilityMetrics.onAnr("v=3.7.5|alipay=12.12.50");
        assertEquals(2, StabilityMetrics.bootCount());
        assertEquals(1, StabilityMetrics.crashCount());
        assertEquals(1, StabilityMetrics.anrCount());
        assertEquals(0.5d, StabilityMetrics.currentCrashRate(), 0.0001);
        assertTrue(StabilityMetrics.bucketSummary().contains("v=3.7.5"));
        StabilityMetrics.resetForTest();
    }
}
