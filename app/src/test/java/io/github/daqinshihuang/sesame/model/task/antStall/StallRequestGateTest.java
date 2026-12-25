package io.github.daqinshihuang.sesame.model.task.antStall;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;

public class StallRequestGateTest {

    @Test
    public void friendUnregisteredCountsAsSuccessNotFailure() {
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                StallRequestGate.toMemberOutcome(StallResultPolicy.Outcome.UNREGISTERED));
    }

    @Test
    public void outcomeMappingKeepsTerminalSemantics() {
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                StallRequestGate.toMemberOutcome(StallResultPolicy.Outcome.RISK_CONTROL));
        assertEquals(MemberResultPolicy.Outcome.QUOTA_LIMIT,
                StallRequestGate.toMemberOutcome(StallResultPolicy.Outcome.QUOTA_LIMIT));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                StallRequestGate.toMemberOutcome(StallResultPolicy.Outcome.SERVER_BUSY));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                StallRequestGate.toMemberOutcome(StallResultPolicy.Outcome.TERMINAL));
        assertEquals(MemberResultPolicy.Outcome.UNSUPPORTED,
                StallRequestGate.toMemberOutcome(StallResultPolicy.Outcome.UNSUPPORTED));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                StallRequestGate.toMemberOutcome(StallResultPolicy.Outcome.ALREADY_DONE));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                StallRequestGate.toMemberOutcome(StallResultPolicy.Outcome.RETRYABLE));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                StallRequestGate.toMemberOutcome(StallResultPolicy.Outcome.UNKNOWN));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN, StallRequestGate.toMemberOutcome(null));
    }

    @Test
    public void sameKeyAttemptsFollowCategory() {
        assertEquals(24, StallRequestGate.maxAttemptsFor(MemberActionBudget.CAT_STALL_TASK));
        assertEquals(6, StallRequestGate.maxAttemptsFor(MemberActionBudget.CAT_STALL_FRIEND));
        assertEquals(3, StallRequestGate.maxAttemptsFor(MemberActionBudget.CAT_STALL_PROJECT));
        assertEquals(4, StallRequestGate.maxAttemptsFor(MemberActionBudget.CAT_STALL_SHOP));
        assertEquals(4, StallRequestGate.maxAttemptsFor(MemberActionBudget.CAT_STALL_OTHER));
    }
}
