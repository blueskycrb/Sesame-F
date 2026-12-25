package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class NativeTabPolicyTest {

    @Test public void rolesFollowUidRegardlessOfNumber() {
        assertEquals("主号 · 12：138****5678", NativeTabPolicy.displaySummary("12：138****5678", true, "a", "a"));
        assertEquals("小号 · ab****cd@qq.com", NativeTabPolicy.displaySummary("2：ab****cd@qq.com", false, "b", "a"));
        assertEquals("主号 · 138****5678", NativeTabPolicy.displaySummary("3：138****5678", false, "a", "a"));
    }

    @Test public void disablingRolesKeepsNumberPreference() {
        assertEquals("1：登录账号未同步", NativeTabPolicy.displaySummary("1：登录账号未同步", true, "a", null));
        assertEquals("登录账号未同步", NativeTabPolicy.displaySummary("1：登录账号未同步", false, "a", null));
    }

    @Test public void nicknameOnly() {
        assertEquals("小明", NativeTabPolicy.displayLabel(" 小明 ", "旧名", "2088001"));
        assertEquals("小明", NativeTabPolicy.displayLabel(null, "小明(138****5678)", "2088001"));
        assertEquals("昵称未同步", NativeTabPolicy.displayLabel("13812345678", "test@qq.com", "2088001"));
        assertEquals("昵称未同步", NativeTabPolicy.displayLabel(null, "2088001", "2088001"));
    }

    @Test public void numberAndMaskedPhone() {
        assertEquals("1：138****5678", NativeTabPolicy.accountSummary(1, "+86 138-1234-5678", null));
        assertEquals("3：138****5678", NativeTabPolicy.accountSummary(3, null, "138****5678"));
        assertEquals("4：登录账号未同步", NativeTabPolicy.accountSummary(4, null, "2088000012345678"));
    }

    @Test public void headerShowsOnlyMaskedLogin() {
        assertEquals("138****5678", NativeTabPolicy.maskedLogin(null, "13812345678"));
        assertEquals("ab****cd@qq.com", NativeTabPolicy.maskedLogin("ab123cd@qq.com", null));
        assertEquals("登录账号未同步", NativeTabPolicy.maskedLogin(null, null));
    }

    @Test public void maskedEmail() {
        assertEquals("2：12****89@qq.com", NativeTabPolicy.accountSummary(2, "123456789@qq.com", null));
        assertEquals("7：****@163.com", NativeTabPolicy.accountSummary(7, "x@163.com", null));
        assertEquals("8：ab****cd@163.com", NativeTabPolicy.accountSummary(8, null, "ab****cd@163.com"));
    }

    @Test
    public void countAndHints() {
        assertEquals("支付宝 · 共 0 个账号", NativeTabPolicy.accountCountLabel(0));
        assertEquals("支付宝 · 共 3 个账号", NativeTabPolicy.accountCountLabel(3));
        assertTrue(NativeTabPolicy.emptyAccountsHint().contains("尚未同步到支付宝账号"));
        assertTrue(NativeTabPolicy.hostRunningHint().contains("强制停止支付宝"));
    }

    @Test
    public void deleteTexts() {
        assertEquals("账号1", NativeTabPolicy.deleteDisplay("账号1", null));
        assertEquals("账号1", NativeTabPolicy.deleteDisplay("账号1", "  "));
        assertEquals("账号1（小明: alipay@a）", NativeTabPolicy.deleteDisplay("账号1", "小明: alipay@a"));
        assertTrue(NativeTabPolicy.deleteConfirmText("账号1（小明: alipay@a）")
                .startsWith("将删除 账号1（小明: alipay@a） 的配置、状态与备份"));
        assertEquals("已删除账号 账号1", NativeTabPolicy.deleteSuccessText("账号1"));
        assertEquals("删除失败，请检查存储权限", NativeTabPolicy.deleteFailedText());
        assertEquals("删除账号", NativeTabPolicy.deleteTitle());
    }
}
