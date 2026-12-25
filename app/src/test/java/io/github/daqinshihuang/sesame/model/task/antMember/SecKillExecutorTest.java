package io.github.daqinshihuang.sesame.model.task.antMember;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

/** 有界池：并发上限、异常隔离、超时返回。 */
public class SecKillExecutorTest {

    @Test
    public void poolIsBounded() {
        assertEquals(5, SecKillExecutor.poolSize());
    }

    @Test
    public void runsAllTasksAndCounts() {
        AtomicInteger counter = new AtomicInteger(0);
        List<Runnable> tasks = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            tasks.add(counter::incrementAndGet);
        }
        int done = SecKillExecutor.runAndWait(tasks, 2000L);
        assertEquals(5, done);
        assertEquals(5, counter.get());
    }

    @Test
    public void oneFailingTaskDoesNotBlockOthers() throws Exception {
        AtomicInteger ok = new AtomicInteger(0);
        List<Runnable> tasks = new ArrayList<>();
        tasks.add(() -> { throw new RuntimeException("boom"); });
        tasks.add(ok::incrementAndGet);
        int done = SecKillExecutor.runAndWait(tasks, 2000L);
        assertEquals(2, done); // 失败任务也计入 done（finally 计数）
        assertEquals(1, ok.get());
    }

    @Test
    public void timeoutReturnsWithoutHanging() {
        List<Runnable> tasks = new ArrayList<>();
        tasks.add(() -> {
            try { Thread.sleep(3000L); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        });
        long t0 = System.currentTimeMillis();
        int done = SecKillExecutor.runAndWait(tasks, 150L);
        long cost = System.currentTimeMillis() - t0;
        assertEquals(0, done);
        assertTrue("应在约 150ms 返回，实际 " + cost, cost < 1500L);
    }

    @Test
    public void emptyTasksReturnZero() {
        assertEquals(0, SecKillExecutor.runAndWait(null, 100L));
        assertEquals(0, SecKillExecutor.runAndWait(new ArrayList<>(), 100L));
    }
}
