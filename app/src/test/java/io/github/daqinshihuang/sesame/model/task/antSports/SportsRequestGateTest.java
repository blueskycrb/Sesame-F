package io.github.daqinshihuang.sesame.model.task.antSports;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;

public class SportsRequestGateTest {

    @Test
    public void outcomeMappingKeepsSemantics() {
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                SportsRequestGate.toMemberOutcome(SportsResultPolicy.Outcome.SUCCESS));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                SportsRequestGate.toMemberOutcome(SportsResultPolicy.Outcome.ALREADY_DONE));
        assertEquals(MemberResultPolicy.Outcome.QUOTA_LIMIT,
                SportsRequestGate.toMemberOutcome(SportsResultPolicy.Outcome.QUOTA_LIMIT));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                SportsRequestGate.toMemberOutcome(SportsResultPolicy.Outcome.RISK_CONTROL));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                SportsRequestGate.toMemberOutcome(SportsResultPolicy.Outcome.SERVER_BUSY));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                SportsRequestGate.toMemberOutcome(SportsResultPolicy.Outcome.RETRYABLE));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                SportsRequestGate.toMemberOutcome(SportsResultPolicy.Outcome.TERMINAL));
        assertEquals(MemberResultPolicy.Outcome.UNSUPPORTED,
                SportsRequestGate.toMemberOutcome(SportsResultPolicy.Outcome.UNSUPPORTED));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                SportsRequestGate.toMemberOutcome(SportsResultPolicy.Outcome.UNKNOWN));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN, SportsRequestGate.toMemberOutcome(null));
    }

    @Test
    public void sameKeyAttemptsFollowCategory() {
        assertEquals(30, SportsRequestGate.maxAttemptsFor(MemberActionBudget.CAT_SPORTS_TASK));
        assertEquals(12, SportsRequestGate.maxAttemptsFor(MemberActionBudget.CAT_SPORTS_WALK));
        assertEquals(12, SportsRequestGate.maxAttemptsFor(MemberActionBudget.CAT_SPORTS_DONATE));
        assertEquals(12, SportsRequestGate.maxAttemptsFor(MemberActionBudget.CAT_SPORTS_MAP));
        assertEquals(60, SportsRequestGate.maxAttemptsFor(MemberActionBudget.CAT_SPORTS_CLUB));
        assertEquals(40, SportsRequestGate.maxAttemptsFor(MemberActionBudget.CAT_SPORTS_ISLAND));
        assertEquals(6, SportsRequestGate.maxAttemptsFor(MemberActionBudget.CAT_SPORTS_ITEM));
        assertEquals(8, SportsRequestGate.maxAttemptsFor(MemberActionBudget.CAT_SPORTS_HOME));
        assertEquals(6, SportsRequestGate.maxAttemptsFor(MemberActionBudget.CAT_SPORTS_OTHER));
    }

    @Test
    public void categoryMappingCoversAllRpcFamilies() {
        assertEquals(MemberActionBudget.CAT_SPORTS_TASK,
                AntSportsRpcCall.categoryOf("com.alipay.sportshealth.biz.rpc.SportsHealthCoinTaskRpc.queryCoinTaskPanel", "[]"));
        assertEquals(MemberActionBudget.CAT_SPORTS_TASK,
                AntSportsRpcCall.categoryOf("com.alipay.sportshealth.biz.rpc.SportsHealthCoinTaskRpc.signInCoinTask", "[]"));
        assertEquals(MemberActionBudget.CAT_SPORTS_HOME,
                AntSportsRpcCall.categoryOf("com.alipay.sportshealth.biz.rpc.sportsHealthHomeRpc.queryEnergyBubbleModule", "[]"));
        assertEquals(MemberActionBudget.CAT_SPORTS_HOME,
                AntSportsRpcCall.categoryOf("com.alipay.neverland.biz.rpc.pickBubbleTaskEnergy",
                        "[{\"source\":\"SPORT\"}]"));
        assertEquals(MemberActionBudget.CAT_SPORTS_ISLAND,
                AntSportsRpcCall.categoryOf("com.alipay.neverland.biz.rpc.pickBubbleTaskEnergy", "[{}]"));
        assertEquals(MemberActionBudget.CAT_SPORTS_ISLAND,
                AntSportsRpcCall.categoryOf("com.alipay.neverland.biz.rpc.queryTaskCenter", "[]"));
        assertEquals(MemberActionBudget.CAT_SPORTS_ITEM,
                AntSportsRpcCall.categoryOf("com.alipay.sportshealth.biz.rpc.SportsHealthItemCenterRpc.exchangeItem", "[]"));
        assertEquals(MemberActionBudget.CAT_SPORTS_DONATE,
                AntSportsRpcCall.categoryOf("alipay.antsports.walk.charity.donate", "[]"));
        assertEquals(MemberActionBudget.CAT_SPORTS_DONATE,
                AntSportsRpcCall.categoryOf("alipay.charity.mobile.donate.walk.exchange", "[]"));
        assertEquals(MemberActionBudget.CAT_SPORTS_WALK,
                AntSportsRpcCall.categoryOf("com.alipay.sportsplay.biz.rpc.walk.go", "[]"));
        assertEquals(MemberActionBudget.CAT_SPORTS_WALK,
                AntSportsRpcCall.categoryOf("alipay.antsports.walk.mail.queryMailList", "[]"));
        assertEquals(MemberActionBudget.CAT_SPORTS_WALK,
                AntSportsRpcCall.categoryOf("alipay.antsports.steps.query", "[]"));
        assertEquals(MemberActionBudget.CAT_SPORTS_MAP,
                AntSportsRpcCall.categoryOf("alipay.tiyubiz.path.map.go", "[]"));
        assertEquals(MemberActionBudget.CAT_SPORTS_CLUB,
                AntSportsRpcCall.categoryOf("alipay.antsports.club.train.trainMember", "[]"));
        assertEquals(MemberActionBudget.CAT_SPORTS_CLUB,
                AntSportsRpcCall.categoryOf("alipay.antsports.club.ranking.queryMemberPriceRanking", "[]"));
        assertEquals(MemberActionBudget.CAT_SPORTS_OTHER,
                AntSportsRpcCall.categoryOf("alipay.antsigncenter.checkAuth", "[]"));
        assertEquals(MemberActionBudget.CAT_SPORTS_OTHER, AntSportsRpcCall.categoryOf(null, "[]"));
    }

    @Test
    public void requestKeyCombinesMethodAndDetail() {
        assertEquals("api", AntSportsRpcCall.requestKey("api", ""));
        assertEquals("api", AntSportsRpcCall.requestKey("api", null));
        assertEquals("api|u1", AntSportsRpcCall.requestKey("api", "u1"));
        assertEquals("api|u1", AntSportsRpcCall.requestKey("api", " u1 "));
    }
}
