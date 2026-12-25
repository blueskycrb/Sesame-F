package io.github.daqinshihuang.sesame.ui.settings;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class SettingActionGateTest {

    @Before
    public void setUp() {
        SettingActionGate.reset();
        SettingMetrics.reset();
    }

    @After
    public void tearDown() {
        SettingActionGate.reset();
    }

    @Test
    public void enterAndExit() {
        assertFalse(SettingActionGate.isBusy());
        assertTrue(SettingActionGate.tryEnter(SettingActionGate.Action.IMPORT));
        assertEquals(SettingActionGate.Action.IMPORT, SettingActionGate.current());
        SettingActionGate.exit(SettingActionGate.Action.IMPORT);
        assertNull(SettingActionGate.current());
    }

    @Test
    public void blocksSecondActionAndCountsRejected() {
        assertTrue(SettingActionGate.tryEnter(SettingActionGate.Action.IMPORT));
        assertFalse(SettingActionGate.tryEnter(SettingActionGate.Action.SAVE));
        assertEquals(1, SettingMetrics.actionRejected());
        assertEquals(SettingActionGate.Action.IMPORT, SettingActionGate.current());
    }

    @Test
    public void exitingWithWrongActionDoesNotRelease() {
        assertTrue(SettingActionGate.tryEnter(SettingActionGate.Action.EXPORT));
        SettingActionGate.exit(SettingActionGate.Action.DELETE);
        assertEquals(SettingActionGate.Action.EXPORT, SettingActionGate.current());
        SettingActionGate.exit(SettingActionGate.Action.EXPORT);
        assertFalse(SettingActionGate.isBusy());
    }

    @Test
    public void nullActionRejected() {
        assertFalse(SettingActionGate.tryEnter(null));
        SettingActionGate.exit(null);
    }

    @Test
    public void onlyOneOfManyThreadsEnters() throws Exception {
        final int threads = 12;
        final CountDownLatch start = new CountDownLatch(1);
        final CountDownLatch done = new CountDownLatch(threads);
        final AtomicInteger winners = new AtomicInteger();
        for (int i = 0; i < threads; i++) {
            new Thread(() -> {
                try {
                    start.await();
                    if (SettingActionGate.tryEnter(SettingActionGate.Action.IMPORT)) winners.incrementAndGet();
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            }).start();
        }
        start.countDown();
        done.await();
        assertEquals(1, winners.get());
        assertEquals(threads - 1, SettingMetrics.actionRejected());
    }
}
