package io.github.daqinshihuang.sesame.model.task.videoRewards;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;

public class VideoRewardsGateTest {

    @Test
    public void resultClassificationKeepsVideoRewardsSemantics() {
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                VideoRewardsRequestGate.classify("{\"error\":0,\"success\":true}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                VideoRewardsRequestGate.classify("{\"resultCode\":\"200\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                VideoRewardsRequestGate.classify("{\"error\":1009}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                VideoRewardsRequestGate.classify("{\"memo\":\"验证后继续\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                VideoRewardsRequestGate.classify("{\"memo\":\"已达上限\"}"));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                VideoRewardsRequestGate.classify("{\"code\":\"102\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNSUPPORTED,
                VideoRewardsRequestGate.classify("{\"resultCode\":\"400000040\"}"));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                VideoRewardsRequestGate.classify("{\"memo\":\"活动已结束\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                VideoRewardsRequestGate.classify("{\"serverGuardReplay\":true,\"error\":1009}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                VideoRewardsRequestGate.classify("{}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                VideoRewardsRequestGate.classify((String) null));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                VideoRewardsRequestGate.classify("  "));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                VideoRewardsRequestGate.classify("not-json"));
    }

    @Test
    public void sameKeyAttemptsFollowCategory() {
        assertEquals(4, VideoRewardsRequestGate.maxAttemptsFor(MemberActionBudget.CAT_VR_WALLET));
        assertEquals(3, VideoRewardsRequestGate.maxAttemptsFor(MemberActionBudget.CAT_VR_RESERVE));
        assertEquals(6, VideoRewardsRequestGate.maxAttemptsFor(MemberActionBudget.CAT_VR_OTHER));
    }

    @Test
    public void categoryMappingCoversVideoRewardsEndpoints() {
        assertEquals(MemberActionBudget.CAT_VR_WALLET,
                VideoRewardsRpcCall.categoryOf("alipay.content.interact.task.wallet.v2",
                        "[{\"walletTab\":\"available\"}]"));
        assertEquals(MemberActionBudget.CAT_VR_RESERVE,
                VideoRewardsRpcCall.categoryOf("alipay.content.interact.task.reserve",
                        "[{\"taskType\":\"reserve\"}]"));
        assertEquals(MemberActionBudget.CAT_VR_OTHER,
                VideoRewardsRpcCall.categoryOf("alipay.content.interact.task.other", "[]"));
    }

    @Test
    public void requestKeyCarriesParameters() {
        assertEquals("api|walletTab=available",
                VideoRewardsRpcCall.requestKey("api", "[{\"pageIndex\":1,\"walletTab\":\"available\"}]"));
        assertEquals("api|taskType=reserve",
                VideoRewardsRpcCall.requestKey("api", "{\"taskType\":\"reserve\"}"));
        assertEquals("api", VideoRewardsRpcCall.requestKey("api", "not-json"));
    }
}
