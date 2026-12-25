package io.github.daqinshihuang.sesame.model.task.antOcean;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;

public class OceanRequestGateTest {

    @Test
    public void outcomeMappingKeepsSemantics() {
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                OceanRequestGate.toMemberOutcome(OceanResultPolicy.Outcome.SUCCESS));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                OceanRequestGate.toMemberOutcome(OceanResultPolicy.Outcome.ALREADY_DONE));
        assertEquals(MemberResultPolicy.Outcome.QUOTA_LIMIT,
                OceanRequestGate.toMemberOutcome(OceanResultPolicy.Outcome.QUOTA_LIMIT));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                OceanRequestGate.toMemberOutcome(OceanResultPolicy.Outcome.RISK_CONTROL));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                OceanRequestGate.toMemberOutcome(OceanResultPolicy.Outcome.SERVER_BUSY));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                OceanRequestGate.toMemberOutcome(OceanResultPolicy.Outcome.RETRYABLE));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                OceanRequestGate.toMemberOutcome(OceanResultPolicy.Outcome.UNKNOWN));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN, OceanRequestGate.toMemberOutcome(null));
    }

    @Test
    public void sameKeyAttemptsFollowCategory() {
        assertEquals(24, OceanRequestGate.maxAttemptsFor(MemberActionBudget.CAT_OCEAN_TASK));
        assertEquals(24, OceanRequestGate.maxAttemptsFor(MemberActionBudget.CAT_OCEAN_REPLICA));
        assertEquals(24, OceanRequestGate.maxAttemptsFor(MemberActionBudget.CAT_OCEAN_ANTFISH_TASK));
        assertEquals(30, OceanRequestGate.maxAttemptsFor(MemberActionBudget.CAT_OCEAN_FRIEND));
        assertEquals(60, OceanRequestGate.maxAttemptsFor(MemberActionBudget.CAT_OCEAN_PROP));
        assertEquals(220, OceanRequestGate.maxAttemptsFor(MemberActionBudget.CAT_OCEAN_ANTFISH));
        assertEquals(8, OceanRequestGate.maxAttemptsFor(MemberActionBudget.CAT_OCEAN_HOME));
        assertEquals(3, OceanRequestGate.maxAttemptsFor(MemberActionBudget.CAT_OCEAN_ANSWER));
        assertEquals(6, OceanRequestGate.maxAttemptsFor(MemberActionBudget.CAT_OCEAN_OTHER));
    }

    @Test
    public void categoryMappingCoversAllRpcFamilies() {
        assertEquals(MemberActionBudget.CAT_OCEAN_HOME,
                AntOceanRpcCall.categoryOf("alipay.antocean.ocean.h5.queryHomePage", "[]"));
        assertEquals(MemberActionBudget.CAT_OCEAN_FRIEND,
                AntOceanRpcCall.categoryOf("alipay.antocean.ocean.h5.queryUserRanking", "[]"));
        assertEquals(MemberActionBudget.CAT_OCEAN_TASK,
                AntOceanRpcCall.categoryOf("alipay.antocean.ocean.h5.queryTaskList", "ANTOCEAN_TASK"));
        assertEquals(MemberActionBudget.CAT_OCEAN_REPLICA,
                AntOceanRpcCall.categoryOf("alipay.antocean.ocean.h5.queryTaskList", "ANTOCEAN_AVATAR_TASK"));
        assertEquals(MemberActionBudget.CAT_OCEAN_PROP,
                AntOceanRpcCall.categoryOf("alipay.antocean.ocean.h5.usePropByType", "[]"));
        assertEquals(MemberActionBudget.CAT_OCEAN_ANSWER,
                AntOceanRpcCall.categoryOf("com.alipay.reading.game.dada.openDailyAnswer.getQuestion", "[]"));
        assertEquals(MemberActionBudget.CAT_OCEAN_ANTFISH,
                AntOceanRpcCall.categoryOf("alipay.antaifish.h5.touchfish", "[]"));
        assertEquals(MemberActionBudget.CAT_OCEAN_ANTFISH_TASK,
                AntOceanRpcCall.categoryOf("com.alipay.antieptask.listTaskopengreen", "[]"));
        assertEquals(MemberActionBudget.CAT_OCEAN_ANTFISH_TASK,
                AntOceanRpcCall.categoryOf("com.alipay.antiep.finishTask", "sceneCode ANTAIFISH"));
        assertEquals(MemberActionBudget.CAT_OCEAN_REPLICA,
                AntOceanRpcCall.categoryOf("com.alipay.antiep.receiveTaskAward", "ANTOCEAN_AVATAR_TASK"));
        assertEquals(MemberActionBudget.CAT_OCEAN_TASK,
                AntOceanRpcCall.categoryOf("com.alipay.antiep.finishTask", "ANTOCEAN_TASK"));
    }

    @Test
    public void requestKeyCombinesMethodAndDetail() {
        assertEquals("api", AntOceanRpcCall.requestKey("api", ""));
        assertEquals("api|u1", AntOceanRpcCall.requestKey("api", "u1"));
    }
}
