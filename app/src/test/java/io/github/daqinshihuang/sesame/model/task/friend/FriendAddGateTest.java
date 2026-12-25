package io.github.daqinshihuang.sesame.model.task.friend;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;

public class FriendAddGateTest {

    @Test
    public void resultCodeClassificationKeepsFriendSemantics() {
        assertEquals(MemberResultPolicy.Outcome.SUCCESS, FriendAddRequestGate.classifyCode(342, ""));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS, FriendAddRequestGate.classifyCode(306, ""));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS, FriendAddRequestGate.classifyCode(0, ""));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS, FriendAddRequestGate.classifyCode(1, ""));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE, FriendAddRequestGate.classifyCode(201, ""));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                FriendAddRequestGate.classifyCode(-1, "人气太旺啦"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL, FriendAddRequestGate.classifyCode(1009, ""));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                FriendAddRequestGate.classifyCode(-1, "账号存在风控"));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY, FriendAddRequestGate.classifyCode(102, ""));
        assertEquals(MemberResultPolicy.Outcome.UNSUPPORTED, FriendAddRequestGate.classifyCode(400000040, ""));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL, FriendAddRequestGate.classifyCode(1004, ""));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                FriendAddRequestGate.classifyCode(-1, "参数错误"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE, FriendAddRequestGate.classifyCode(500, ""));
    }

    @Test
    public void jsonClassificationDelegatesToSharedPolicy() {
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                FriendAddRequestGate.classify("{\"resultCode\":342}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                FriendAddRequestGate.classify("{\"success\":true}"));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                FriendAddRequestGate.classify("{\"code\":102}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                FriendAddRequestGate.classify("{\"resultCode\":1009}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                FriendAddRequestGate.classify("{\"memo\":\"操作频繁\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                FriendAddRequestGate.classify("{\"resultDesc\":\"已达上限\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                FriendAddRequestGate.classify("{\"serverGuardReplay\":true,\"resultCode\":1009}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                FriendAddRequestGate.classify("{}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                FriendAddRequestGate.classify((String) null));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                FriendAddRequestGate.classify("  "));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                FriendAddRequestGate.classify("not-json"));
    }

    @Test
    public void sameKeyAttemptsFollowCategory() {
        assertEquals(2, FriendAddRequestGate.maxAttemptsFor(MemberActionBudget.CAT_FRIEND_ADD));
        assertEquals(4, FriendAddRequestGate.maxAttemptsFor(MemberActionBudget.CAT_FRIEND_RECOMMEND));
        assertEquals(4, FriendAddRequestGate.maxAttemptsFor(MemberActionBudget.CAT_FRIEND_RANK));
        assertEquals(6, FriendAddRequestGate.maxAttemptsFor(MemberActionBudget.CAT_FRIEND_OTHER));
    }

    @Test
    public void categoryMappingCoversFriendAddEndpoints() {
        assertEquals(MemberActionBudget.CAT_FRIEND_RANK,
                FriendAddRpcCall.categoryOf(
                        "alipay.antforest.forest.h5.queryDessertBattleRankInfo", "[]"));
        assertEquals(MemberActionBudget.CAT_FRIEND_RECOMMEND,
                FriendAddRpcCall.categoryOf("alipay.mobile.relation.getRecommendList", "[]"));
        assertEquals(MemberActionBudget.CAT_FRIEND_ADD,
                FriendAddRpcCall.categoryOf("alipay.mobile.relation.addFriendRequest", "[]"));
        assertEquals(MemberActionBudget.CAT_FRIEND_OTHER,
                FriendAddRpcCall.categoryOf("api.other", "[]"));
    }

    @Test
    public void requestKeyCarriesTargetAndSource() {
        assertEquals("api|targetUserId=u1",
                FriendAddRpcCall.requestKey("api",
                        "[{\"targetUserId\":\"u1\",\"source\":\"by_antforest\"}]"));
        assertEquals("api|userId=u2",
                FriendAddRpcCall.requestKey("api", "{\"userId\":\"u2\"}"));
        assertEquals("api|source=s1",
                FriendAddRpcCall.requestKey("api", "[{\"source\":\"s1\"}]"));
        assertEquals("api", FriendAddRpcCall.requestKey("api", "not-json"));
    }
}
