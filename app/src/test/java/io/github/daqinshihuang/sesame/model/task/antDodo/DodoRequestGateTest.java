package io.github.daqinshihuang.sesame.model.task.antDodo;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;

public class DodoRequestGateTest {

    @Test
    public void outcomeMappingKeepsSemantics() {
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                DodoRequestGate.toMemberOutcome(DodoResultPolicy.Outcome.SUCCESS));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                DodoRequestGate.toMemberOutcome(DodoResultPolicy.Outcome.ALREADY_DONE));
        assertEquals(MemberResultPolicy.Outcome.QUOTA_LIMIT,
                DodoRequestGate.toMemberOutcome(DodoResultPolicy.Outcome.QUOTA_FULL));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                DodoRequestGate.toMemberOutcome(DodoResultPolicy.Outcome.RISK_CONTROL));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                DodoRequestGate.toMemberOutcome(DodoResultPolicy.Outcome.SERVER_BUSY));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                DodoRequestGate.toMemberOutcome(DodoResultPolicy.Outcome.RETRYABLE));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                DodoRequestGate.toMemberOutcome(DodoResultPolicy.Outcome.UNKNOWN));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN, DodoRequestGate.toMemberOutcome(null));
    }

    @Test
    public void sameKeyAttemptsFollowCategory() {
        assertEquals(40, DodoRequestGate.maxAttemptsFor(MemberActionBudget.CAT_DODO_TASK));
        assertEquals(40, DodoRequestGate.maxAttemptsFor(MemberActionBudget.CAT_DODO_BOOK));
        assertEquals(40, DodoRequestGate.maxAttemptsFor(MemberActionBudget.CAT_DODO_PROP));
        assertEquals(24, DodoRequestGate.maxAttemptsFor(MemberActionBudget.CAT_DODO_COLLECT));
        assertEquals(60, DodoRequestGate.maxAttemptsFor(MemberActionBudget.CAT_DODO_GIFT));
        assertEquals(12, DodoRequestGate.maxAttemptsFor(MemberActionBudget.CAT_DODO_CARD));
        assertEquals(12, DodoRequestGate.maxAttemptsFor(MemberActionBudget.CAT_DODO_HOME));
        assertEquals(4, DodoRequestGate.maxAttemptsFor(MemberActionBudget.CAT_DODO_FRIEND));
        assertEquals(6, DodoRequestGate.maxAttemptsFor(MemberActionBudget.CAT_DODO_OTHER));
    }

    @Test
    public void categoryMappingCoversAllRpcFamilies() {
        assertEquals(MemberActionBudget.CAT_DODO_HOME,
                AntDodoRpcCall.categoryOf("alipay.antdodo.rpc.h5.homePage", "[]"));
        assertEquals(MemberActionBudget.CAT_DODO_HOME,
                AntDodoRpcCall.categoryOf("alipay.antdodo.rpc.h5.queryAnimalStatus", "[]"));
        assertEquals(MemberActionBudget.CAT_DODO_HOME,
                AntDodoRpcCall.categoryOf("alipay.antdodo.rpc.h5.queryMyAchievement", "[]"));
        assertEquals(MemberActionBudget.CAT_DODO_HOME,
                AntDodoRpcCall.categoryOf("alipay.antdodo.rpc.h5.queryMedalAndConfig", "[]"));
        assertEquals(MemberActionBudget.CAT_DODO_TASK,
                AntDodoRpcCall.categoryOf("alipay.antdodo.rpc.h5.taskEntrance", "[]"));
        assertEquals(MemberActionBudget.CAT_DODO_TASK,
                AntDodoRpcCall.categoryOf("alipay.antdodo.rpc.h5.taskList", "[]"));
        assertEquals(MemberActionBudget.CAT_DODO_TASK,
                AntDodoRpcCall.categoryOf("com.alipay.antiep.finishTask", "[]"));
        assertEquals(MemberActionBudget.CAT_DODO_TASK,
                AntDodoRpcCall.categoryOf("com.alipay.antiep.receiveTaskAward", "[]"));
        assertEquals(MemberActionBudget.CAT_DODO_COLLECT,
                AntDodoRpcCall.categoryOf("alipay.antdodo.rpc.h5.collect", "[]"));
        assertEquals(MemberActionBudget.CAT_DODO_PROP,
                AntDodoRpcCall.categoryOf("alipay.antdodo.rpc.h5.propList", "[]"));
        assertEquals(MemberActionBudget.CAT_DODO_PROP,
                AntDodoRpcCall.categoryOf("alipay.antdodo.rpc.h5.consumeProp", "[]"));
        assertEquals(MemberActionBudget.CAT_DODO_BOOK,
                AntDodoRpcCall.categoryOf("alipay.antdodo.rpc.h5.queryBookList", "[]"));
        assertEquals(MemberActionBudget.CAT_DODO_BOOK,
                AntDodoRpcCall.categoryOf("alipay.antdodo.rpc.h5.queryBookInfo", "[]"));
        assertEquals(MemberActionBudget.CAT_DODO_BOOK,
                AntDodoRpcCall.categoryOf("alipay.antdodo.rpc.h5.queryBookAnimalList", "[]"));
        assertEquals(MemberActionBudget.CAT_DODO_BOOK,
                AntDodoRpcCall.categoryOf("alipay.antdodo.rpc.h5.generateBookMedal", "[]"));
        assertEquals(MemberActionBudget.CAT_DODO_GIFT,
                AntDodoRpcCall.categoryOf("alipay.antdodo.rpc.h5.social", "[]"));
        assertEquals(MemberActionBudget.CAT_DODO_FRIEND,
                AntDodoRpcCall.categoryOf("alipay.antdodo.rpc.h5.queryFriend", "[]"));
        assertEquals(MemberActionBudget.CAT_DODO_CARD,
                AntDodoRpcCall.categoryOf("alipay.antdodo.rpc.h5.scratchCard", "[]"));
        assertEquals(MemberActionBudget.CAT_DODO_OTHER,
                AntDodoRpcCall.categoryOf("alipay.antdodo.rpc.h5.unknownApi", "[]"));
        assertEquals(MemberActionBudget.CAT_DODO_OTHER, AntDodoRpcCall.categoryOf(null, "[]"));
    }

    @Test
    public void requestKeyCombinesMethodAndDetail() {
        assertEquals("api", AntDodoRpcCall.requestKey("api", ""));
        assertEquals("api", AntDodoRpcCall.requestKey("api", null));
        assertEquals("api|u1", AntDodoRpcCall.requestKey("api", "u1"));
        assertEquals("api|u1", AntDodoRpcCall.requestKey("api", " u1 "));
    }
}
