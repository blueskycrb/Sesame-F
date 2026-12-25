package io.github.daqinshihuang.sesame.model.task.rewardSupport;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;

public class RewardSupportGateTest {

    @Test
    public void resultClassificationKeepsRewardSupportSemantics() {
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                RewardSupportRequestGate.classify("{\"error\":0,\"success\":true}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                RewardSupportRequestGate.classify("{\"success\":true}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                RewardSupportRequestGate.classify("{\"error\":1009}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                RewardSupportRequestGate.classify("{\"resultCode\":\"1009\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                RewardSupportRequestGate.classify("{\"errorMessage\":\"访问被拒绝\"}"));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                RewardSupportRequestGate.classify("{\"error\":102}"));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                RewardSupportRequestGate.classify("{\"desc\":\"系统繁忙\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNSUPPORTED,
                RewardSupportRequestGate.classify("{\"resultCode\":\"400000040\"}"));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                RewardSupportRequestGate.classify("{\"resultCode\":\"1004\"}"));
        // 单任务上限 / 已领取只停该项，不熔断整轮
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                RewardSupportRequestGate.classify("{\"memo\":\"已达上限\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                RewardSupportRequestGate.classify("{\"resultCode\":\"CAPTCHA_BLOCK\"}"));
        // ServerGuard 本地冷却回放不是新的服务端失败：不累计熔断
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                RewardSupportRequestGate.classify("{\"serverGuardReplay\":true,\"error\":1009}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                RewardSupportRequestGate.classify("{}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                RewardSupportRequestGate.classify((String) null));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                RewardSupportRequestGate.classify("  "));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                RewardSupportRequestGate.classify("not-json"));
    }

    @Test
    public void sameKeyAttemptsFollowCategory() {
        assertEquals(12, RewardSupportRequestGate.maxAttemptsFor(MemberActionBudget.CAT_REWARD_QUERY));
        assertEquals(4, RewardSupportRequestGate.maxAttemptsFor(MemberActionBudget.CAT_REWARD_CASH_PROBE));
        assertEquals(6, RewardSupportRequestGate.maxAttemptsFor(MemberActionBudget.CAT_REWARD_CASH_STATUS));
        assertEquals(6, RewardSupportRequestGate.maxAttemptsFor(MemberActionBudget.CAT_REWARD_CASH_BENEFIT));
        assertEquals(3, RewardSupportRequestGate.maxAttemptsFor(MemberActionBudget.CAT_REWARD_CASH_SIGN));
        assertEquals(3, RewardSupportRequestGate.maxAttemptsFor(MemberActionBudget.CAT_REWARD_CASH_RECEIVE));
        assertEquals(6, RewardSupportRequestGate.maxAttemptsFor(MemberActionBudget.CAT_REWARD_OTHER));
    }

    @Test
    public void categoryMappingCoversRewardSupportEndpoints() {
        assertEquals(MemberActionBudget.CAT_REWARD_CASH_STATUS,
                RewardSupportRpcCall.categoryOf("alipay.membertangram.biz.rpc.newtaskcenter.signStatusQuery",
                        "[{\"activityId\":\"SIGN_TASK_CENTER\"}]"));
        assertEquals(MemberActionBudget.CAT_REWARD_CASH_BENEFIT,
                RewardSupportRpcCall.categoryOf("alipay.membertangram.biz.rpc.newtaskcenter.benefitInfosQuery",
                        "[{\"activityId\":\"SIGN_TASK_CENTER\"}]"));
        assertEquals(MemberActionBudget.CAT_REWARD_CASH_SIGN,
                RewardSupportRpcCall.categoryOf("alipay.membertangram.biz.rpc.newtaskcenter.doSign",
                        "[{\"activityId\":\"SIGN_TASK_CENTER\"}]"));
        assertEquals(MemberActionBudget.CAT_REWARD_CASH_RECEIVE,
                RewardSupportRpcCall.categoryOf("alipay.membertangram.biz.rpc.newtaskcenter.receiveCash",
                        "[{\"activityId\":\"SIGN_TASK_CENTER\"}]"));
        assertEquals(MemberActionBudget.CAT_REWARD_CASH_PROBE,
                RewardSupportRpcCall.categoryOf("alipay.membertangram.biz.rpc.newtaskcenter.queryTaskList",
                        "[]"));
        assertEquals(MemberActionBudget.CAT_REWARD_QUERY,
                RewardSupportRpcCall.categoryOf("alipay.member.other.querySomething", "[]"));
        assertEquals(MemberActionBudget.CAT_REWARD_OTHER,
                RewardSupportRpcCall.categoryOf("unknown.api", "[]"));
    }

    @Test
    public void requestKeyCarriesKeyParameters() {
        assertEquals("api|activityId=SIGN_TASK_CENTER",
                RewardSupportRpcCall.requestKey("api", "[{\"activityId\":\"SIGN_TASK_CENTER\"}]"));
        assertEquals("api|taskCode=t1",
                RewardSupportRpcCall.requestKey("api", "{\"taskCode\":\"t1\"}"));
        assertEquals("api", RewardSupportRpcCall.requestKey("api", "not-json"));
    }
}
