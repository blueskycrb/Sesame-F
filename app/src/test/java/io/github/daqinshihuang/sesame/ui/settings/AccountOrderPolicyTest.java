package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;

import org.junit.Test;

public class AccountOrderPolicyTest {

    @Test
    public void accountKeyChangesWithAnyField() {
        String base = AccountOrderPolicy.accountKey("u1", "a@b.c", "昵称", 1, true);
        assertEquals(base, AccountOrderPolicy.accountKey("u1", "a@b.c", "昵称", 1, true));
        assertFalse(base.equals(AccountOrderPolicy.accountKey("u2", "a@b.c", "昵称", 1, true)));
        assertFalse(base.equals(AccountOrderPolicy.accountKey("u1", "a@b.c", "昵称", 2, true)));
        assertFalse(base.equals(AccountOrderPolicy.accountKey("u1", "a@b.c", "昵称", 1, false)));
    }

    @Test
    public void dirtyAndRefreshUseOrderSensitiveCompare() {
        assertFalse(AccountOrderPolicy.isDirty(Arrays.asList("a", "b"), Arrays.asList("a", "b")));
        assertTrue(AccountOrderPolicy.isDirty(Arrays.asList("a", "b"), Arrays.asList("b", "a")));
        assertTrue(AccountOrderPolicy.isDirty(Arrays.asList("a"), Collections.<String>emptyList()));
        assertFalse(AccountOrderPolicy.isDirty(null, null));
        assertFalse(AccountOrderPolicy.listChanged(Arrays.asList("a"), Arrays.asList("a")));
        assertTrue(AccountOrderPolicy.listChanged(Collections.<String>emptyList(), Arrays.asList("a")));
    }

    @Test
    public void parseDisplayNumberAcceptsOnlyOneTo9999() {
        assertEquals(Integer.valueOf(1), AccountOrderPolicy.parseDisplayNumber("1"));
        assertEquals(Integer.valueOf(42), AccountOrderPolicy.parseDisplayNumber(" 42 "));
        assertEquals(Integer.valueOf(9999), AccountOrderPolicy.parseDisplayNumber("9999"));
        assertNull(AccountOrderPolicy.parseDisplayNumber("0"));
        assertNull(AccountOrderPolicy.parseDisplayNumber("-1"));
        assertNull(AccountOrderPolicy.parseDisplayNumber("10000"));
        assertNull(AccountOrderPolicy.parseDisplayNumber("1a"));
        assertNull(AccountOrderPolicy.parseDisplayNumber("1.5"));
        assertNull(AccountOrderPolicy.parseDisplayNumber(""));
        assertNull(AccountOrderPolicy.parseDisplayNumber(null));
    }

    @Test
    public void texts() {
        assertTrue(AccountOrderPolicy.withLocalKept("已刷新").endsWith("（本地未保存的修改已保留）"));
        assertTrue(AccountOrderPolicy.refreshOverwriteText(3).contains("共 3 个"));
        assertEquals("覆盖", AccountOrderPolicy.confirmOverwrite());
        assertEquals("保留修改", AccountOrderPolicy.keepLocal());
        assertEquals("放弃", AccountOrderPolicy.discardConfirm());
        assertEquals("继续编辑", AccountOrderPolicy.discardCancel());
        assertEquals("保存成功！", AccountOrderPolicy.saveSuccessToast());
        assertEquals("账号列表为空，无需保存", AccountOrderPolicy.saveEmptyToast());
        assertEquals("已移除，点「保存」生效", AccountOrderPolicy.removedToast());
        assertTrue(AccountOrderPolicy.checkedToast(true).startsWith("已勾选"));
        assertTrue(AccountOrderPolicy.checkedToast(false).startsWith("已取消勾选"));
        assertEquals("请输入 1–9999 的整数", AccountOrderPolicy.displayNumberError());
        assertEquals("保存失败，请检查存储权限", AccountOrderPolicy.globalSaveFailedToast());
    }
}
