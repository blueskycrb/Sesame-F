package io.github.daqinshihuang.sesame.model.base;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class TaskRateLimiterTest {

    @Before
    public void setUp() {
        TaskRateLimiter.resetStateForTest();
    }

    @After
    public void tearDown() {
        TaskRateLimiter.resetStateForTest();
    }

    @Test
    public void moduleRiskOnlySlowsItsOwnModuleKeys() {
        TaskRateLimiter.reportModuleRisk("AntFarm", 1000L);
        long now = System.currentTimeMillis();

        // 首次命中即为基础间隔的 2 倍
        assertEquals(2000L, TaskRateLimiter.moduleInterval("AntFarm.donation", now));
        assertTrue(TaskRateLimiter.hasModuleBackoff("AntFarm"));
        // 其它模块不受影响
        assertEquals(0L, TaskRateLimiter.moduleInterval("AntOrchard.spreadManure", now));
        assertFalse(TaskRateLimiter.hasModuleBackoff("AntOrchard"));
    }

    @Test
    public void repeatedModuleRiskDoublesInterval() {
        TaskRateLimiter.reportModuleRisk("AntOcean", 1000L);
        TaskRateLimiter.reportModuleRisk("AntOcean", 1000L);
        long now = System.currentTimeMillis();

        assertEquals(4000L, TaskRateLimiter.moduleInterval("AntOcean.queryTaskList", now));
    }

    @Test
    public void keyLevelFailureBackoffStillWorks() {
        TaskRateLimiter.reportFailure("AntStall.taskList", 1000L);
        TaskRateLimiter.reportFailure("AntStall.taskList", 1000L);

        assertTrue(TaskRateLimiter.hasBackoff("AntStall.taskList"));
        TaskRateLimiter.reportSuccess("AntStall.taskList");
        assertFalse(TaskRateLimiter.hasBackoff("AntStall.taskList"));
    }

    @Test
    public void resetStateClearsModuleBackoff() {
        TaskRateLimiter.reportModuleRisk("AntSports", 1000L);
        TaskRateLimiter.resetStateForTest();

        assertFalse(TaskRateLimiter.hasModuleBackoff("AntSports"));
        assertEquals(0L, TaskRateLimiter.moduleInterval("AntSports.sign", System.currentTimeMillis()));
    }
}
