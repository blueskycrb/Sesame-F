package io.github.daqinshihuang.sesame.rpc.bridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.lang.reflect.InvocationTargetException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class RpcCallTimeoutTest {

    @Test
    public void returnsResultBeforeDeadline() throws Exception {
        assertEquals("ok", RpcCallTimeout.call(() -> "ok", 1000L));
    }

    @Test
    public void timesOutAndInterruptsBlockedCall() throws Exception {
        CountDownLatch interrupted = new CountDownLatch(1);

        assertThrows(TimeoutException.class, () -> RpcCallTimeout.call(() -> {
            try {
                Thread.sleep(5000L);
            } catch (InterruptedException e) {
                interrupted.countDown();
                throw e;
            }
            return null;
        }, 50L));

        assertTrue("超时后必须中断仍在等待的宿主调用", interrupted.await(1L, TimeUnit.SECONDS));
    }

    @Test
    public void preservesReflectionFailureForBridgeSpecificHandling() {
        IllegalStateException cause = new IllegalStateException("host failure");
        InvocationTargetException failure = new InvocationTargetException(cause);

        InvocationTargetException thrown = assertThrows(InvocationTargetException.class,
                () -> RpcCallTimeout.call(() -> {
                    throw failure;
                }, 1000L));

        assertSame(failure, thrown);
        assertSame(cause, thrown.getCause());
    }
}
