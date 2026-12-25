package io.github.daqinshihuang.sesame.util;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** STEP 8.5 / 8.13：异常防火墙测试（模块回调异常绝不外抛）。 */
public class HookExceptionFirewallTest {

    @Test
    public void guardSwallowsException() {
        HookExceptionFirewall.resetForTest();
        int before = HookExceptionFirewall.totalCaught();
        // 若防火墙失效，此处会抛出 RuntimeException 导致测试失败
        HookExceptionFirewall.guard("test#before", () -> {
            throw new RuntimeException("模拟模块 Hook 异常");
        });
        assertEquals(before + 1, HookExceptionFirewall.totalCaught());
    }

    @Test
    public void guardReturnsFallbackOnException() {
        HookExceptionFirewall.resetForTest();
        Integer result = HookExceptionFirewall.guard("test#after", () -> {
            throw new IllegalStateException("模拟异常");
        }, -1);
        assertEquals(Integer.valueOf(-1), result);
    }

    @Test
    public void guardPassesThroughNormalResult() {
        HookExceptionFirewall.resetForTest();
        String result = HookExceptionFirewall.guard("test#after", () -> "ok", "fallback");
        assertEquals("ok", result);
    }
}
