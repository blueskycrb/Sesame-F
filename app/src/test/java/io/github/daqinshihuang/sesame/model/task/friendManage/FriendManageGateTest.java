package io.github.daqinshihuang.sesame.model.task.friendManage;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;

public class FriendManageGateTest {

    @Test
    public void resultClassificationKeepsFriendManageSemantics() {
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                FriendManageRequestGate.classify("{\"error\":100}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                FriendManageRequestGate.classify("{\"success\":true}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                FriendManageRequestGate.classify("{\"resultCode\":\"100\"}"));
        // 对方已不是好友：按已完成收尾，不熔断整轮
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                FriendManageRequestGate.classify("{\"error\":305}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                FriendManageRequestGate.classify("{\"errorMessage\":\"对方不是好友\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                FriendManageRequestGate.classify("{\"resultCode\":\"1009\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                FriendManageRequestGate.classify("{\"memo\":\"操作频繁\"}"));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                FriendManageRequestGate.classify("{\"code\":\"102\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNSUPPORTED,
                FriendManageRequestGate.classify("{\"resultCode\":\"400000040\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                FriendManageRequestGate.classify("{\"memo\":\"已达上限\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                FriendManageRequestGate.classify("{\"serverGuardReplay\":true,\"resultCode\":\"1009\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                FriendManageRequestGate.classify("{}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                FriendManageRequestGate.classify((String) null));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                FriendManageRequestGate.classify("  "));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                FriendManageRequestGate.classify("not-json"));
    }

    @Test
    public void sameKeyAttemptsFollowCategory() {
        assertEquals(3, FriendManageRequestGate.maxAttemptsFor(MemberActionBudget.CAT_FM_DELETE));
        assertEquals(3, FriendManageRequestGate.maxAttemptsFor(MemberActionBudget.CAT_FM_REMARK));
        assertEquals(6, FriendManageRequestGate.maxAttemptsFor(MemberActionBudget.CAT_FM_OTHER));
    }

    @Test
    public void categoryMappingCoversFriendManageEndpoints() {
        assertEquals(MemberActionBudget.CAT_FM_DELETE,
                FriendManageRpcCall.categoryOf("alipay.mobile.relation.handleFriendship",
                        "[{\"targetUserId\":\"u1\"}]"));
        assertEquals(MemberActionBudget.CAT_FM_REMARK,
                FriendManageRpcCall.categoryOf("alipay.mobile.relation.setRemark",
                        "[{\"targetUserId\":\"u1\"}]"));
        assertEquals(MemberActionBudget.CAT_FM_OTHER,
                FriendManageRpcCall.categoryOf("alipay.mobile.relation.other", "[]"));
    }

    @Test
    public void requestKeyCarriesTargetUser() {
        assertEquals("alipay.mobile.relation.handleFriendship|targetUserId=u1",
                FriendManageRpcCall.requestKey("alipay.mobile.relation.handleFriendship",
                        "[{\"alipayAccount\":\"a\",\"bizType\":\"2\",\"targetUserId\":\"u1\"}]"));
        assertEquals("api|remarkName=好友A",
                FriendManageRpcCall.requestKey("api", "{\"remarkName\":\"好友A\"}"));
        assertEquals("api", FriendManageRpcCall.requestKey("api", "not-json"));
    }
}
