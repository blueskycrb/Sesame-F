package io.github.daqinshihuang.sesame.data.modelFieldExt;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;

import io.github.daqinshihuang.sesame.data.AccountSwitchConfig;

public class AccountSwitchFinalAccountModelFieldTest {

    private static final String UID_1 = "2088000000000001";
    private static final String UID_4 = "2088000000000004";

    @Test
    public void legacyIndexUsesDisplayedSnapshotAfterAccountReorder() {
        List<AccountSwitchConfig.Account> reordered = Arrays.asList(account(UID_4), account(UID_1));
        List<String> displayed = Arrays.asList(UID_1, UID_4);

        assertEquals(UID_1, AccountSwitchFinalAccountModelField.resolveAccountUid(
                "0", reordered, displayed));
    }

    @Test
    public void uidSelectionDoesNotDependOnListOrder() {
        List<AccountSwitchConfig.Account> reordered = Arrays.asList(account(UID_4), account(UID_1));

        assertEquals(UID_1, AccountSwitchFinalAccountModelField.resolveAccountUid(
                UID_1, reordered, Arrays.asList(UID_4, UID_1)));
    }

    @Test
    public void rejectsUnknownSelection() {
        assertNull(AccountSwitchFinalAccountModelField.resolveAccountUid(
                "9", Arrays.asList(account(UID_1)), Arrays.asList(UID_1)));
    }

    private static AccountSwitchConfig.Account account(String uid) {
        return new AccountSwitchConfig.Account(uid, uid + "@example.com", uid);
    }
}
