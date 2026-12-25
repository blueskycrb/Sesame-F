package io.github.daqinshihuang.sesame.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class AccountSwitchDisplayNumberTest {
    @Test
    public void displayNumberIsIndependentFromUidAndEnabledState() {
        AccountSwitchConfig.Account account =
                new AccountSwitchConfig.Account("uid-1", "login", "name", 7, false);
        AccountSwitchConfig.Account copy = account.copy();

        assertEquals("uid-1", copy.getUid());
        assertEquals(7, copy.getDisplayNumber());
        assertTrue(!copy.isEnabled());

        copy.setDisplayNumber(-2);
        assertEquals(0, copy.getDisplayNumber());
        assertEquals("uid-1", copy.getUid());
    }

    @Test
    public void displayOrderDoesNotReorderSwitchExecutionList() {
        AccountSwitchConfig.Account a = account("2088100000000001", 1, true);
        AccountSwitchConfig.Account b = account("2088100000000002", 2, false);
        AccountSwitchConfig.Account c = account("2088100000000003", 3, true);
        AccountSwitchConfig.Account unlisted = account("2088100000000004", 4, true);
        List<AccountSwitchConfig.Account> original = Arrays.asList(a, b, c, unlisted);

        List<AccountSwitchConfig.Account> result = AccountSwitchConfig.applyDisplayOrder(
                original, Arrays.asList(c.getUid(), a.getUid(), b.getUid()));

        assertEquals(Arrays.asList(a.getUid(), b.getUid(), c.getUid(), unlisted.getUid()),
                Arrays.asList(result.get(0).getUid(), result.get(1).getUid(),
                        result.get(2).getUid(), result.get(3).getUid()));
        assertEquals(2, result.get(0).getDisplayNumber());
        assertEquals(3, result.get(1).getDisplayNumber());
        assertEquals(1, result.get(2).getDisplayNumber());
        assertEquals(0, result.get(3).getDisplayNumber());
        assertTrue(!result.get(1).isEnabled());
        assertEquals(1, a.getDisplayNumber());
    }

    private static AccountSwitchConfig.Account account(String uid, int number, boolean enabled) {
        return new AccountSwitchConfig.Account(uid, uid, uid, number, enabled);
    }
}
