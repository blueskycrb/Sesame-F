package io.github.daqinshihuang.sesame.model.task.sesameSports;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;

public class SesameSportsRequestGateTest {

    @Test
    public void resultClassificationKeepsSemantics() {
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                SesameSportsRequestGate.classify("1009", "", "", ""));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                SesameSportsRequestGate.classify("", "", "操作频繁，请稍后再试", ""));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                SesameSportsRequestGate.classify("102", "", "", ""));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                SesameSportsRequestGate.classify("", "", "服务器开小差了", ""));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                SesameSportsRequestGate.classify("1004", "", "", ""));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                SesameSportsRequestGate.classify("", "", "FAIL_SYS_ILLEGAL_ACCESS", ""));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                SesameSportsRequestGate.classify("", "", "DAILY_LIMIT", ""));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                SesameSportsRequestGate.classify("", "", "SIGNED::明日再来", ""));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                SesameSportsRequestGate.classify("INSUFFICIENT_POINTS", "", "积分不足", ""));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                SesameSportsRequestGate.classify("", "", "该任务已领取过", ""));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                SesameSportsRequestGate.classify("3000", "", "", ""));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                SesameSportsRequestGate.classify("", "", "网络超时", ""));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                SesameSportsRequestGate.classify("SUCCESS", "", "", ""));
        // doneTask 先试 messi 前缀、失败再回退老前缀：第一次 NOT_SUPPORT 不能熔断整轮
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                SesameSportsRequestGate.classify("", "NOT_SUPPORT_CURRENT_REQUEST", "", ""));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                SesameSportsRequestGate.classify(null, null, null, null));
    }

    @Test
    public void sameKeyAttemptsFollowCategory() {
        assertEquals(260, SesameSportsRequestGate.maxAttemptsFor(MemberActionBudget.CAT_DOGSPORT_FORWARD));
        assertEquals(120, SesameSportsRequestGate.maxAttemptsFor(MemberActionBudget.CAT_DOGSPORT_TASK));
        assertEquals(80, SesameSportsRequestGate.maxAttemptsFor(MemberActionBudget.CAT_DOGSPORT_HOME));
        assertEquals(30, SesameSportsRequestGate.maxAttemptsFor(MemberActionBudget.CAT_DOGSPORT_RECORD));
        assertEquals(8, SesameSportsRequestGate.maxAttemptsFor(MemberActionBudget.CAT_DOGSPORT_SIGN));
        assertEquals(8, SesameSportsRequestGate.maxAttemptsFor(MemberActionBudget.CAT_DOGSPORT_CLAM));
        assertEquals(8, SesameSportsRequestGate.maxAttemptsFor(MemberActionBudget.CAT_DOGSPORT_MINING));
        assertEquals(4, SesameSportsRequestGate.maxAttemptsFor(MemberActionBudget.CAT_DOGSPORT_SCRATCH));
        assertEquals(6, SesameSportsRequestGate.maxAttemptsFor(MemberActionBudget.CAT_DOGSPORT_OTHER));
    }

    @Test
    public void categoryMappingCoversAllRpcFamilies() {
        assertEquals(MemberActionBudget.CAT_DOGSPORT_CLAM,
                SesameSportsRpcCall.categoryOf("mtop.alisports.play.clam.autoopen"));
        assertEquals(MemberActionBudget.CAT_DOGSPORT_MINING,
                SesameSportsRpcCall.categoryOf("mtop.alisports.play.mining.realtimeinfo"));
        assertEquals(MemberActionBudget.CAT_DOGSPORT_SCRATCH,
                SesameSportsRpcCall.categoryOf("mtop.alisports.play.scratch.index"));
        assertEquals(MemberActionBudget.CAT_DOGSPORT_SIGN,
                SesameSportsRpcCall.categoryOf("mtop.alisports.play.dog.common.sign"));
        assertEquals(MemberActionBudget.CAT_DOGSPORT_SIGN,
                SesameSportsRpcCall.categoryOf("mtop.alisports.messi.sign.sign"));
        assertEquals(MemberActionBudget.CAT_DOGSPORT_FORWARD,
                SesameSportsRpcCall.categoryOf("mtop.alisports.play.dog.common.forward"));
        assertEquals(MemberActionBudget.CAT_DOGSPORT_RECORD,
                SesameSportsRpcCall.categoryOf("mtop.alisports.play.dog.common.listplayingrecord"));
        assertEquals(MemberActionBudget.CAT_DOGSPORT_RECORD,
                SesameSportsRpcCall.categoryOf("mtop.alisports.play.dog.common.changeplayingrecord"));
        assertEquals(MemberActionBudget.CAT_DOGSPORT_RECORD,
                SesameSportsRpcCall.categoryOf("mtop.alisports.play.dog.common.queryAward"));
        assertEquals(MemberActionBudget.CAT_DOGSPORT_RECORD,
                SesameSportsRpcCall.categoryOf("mtop.alisports.play.dog.common.chooseAwardPlay"));
        assertEquals(MemberActionBudget.CAT_DOGSPORT_TASK,
                SesameSportsRpcCall.categoryOf("mtop.alisports.messi.taskcenter.getTaskModuleInfo"));
        assertEquals(MemberActionBudget.CAT_DOGSPORT_TASK,
                SesameSportsRpcCall.categoryOf("mtop.alisports.messi.taskcenter.preDone"));
        assertEquals(MemberActionBudget.CAT_DOGSPORT_TASK,
                SesameSportsRpcCall.categoryOf("mtop.alisports.messi.taskcenter.grant"));
        assertEquals(MemberActionBudget.CAT_DOGSPORT_TASK,
                SesameSportsRpcCall.categoryOf("mtop.alisports.activity.taskcenter.done"));
        assertEquals(MemberActionBudget.CAT_DOGSPORT_TASK,
                SesameSportsRpcCall.categoryOf("mtop.alisports.activity.quest.quest.miniAppIndexVisit"));
        assertEquals(MemberActionBudget.CAT_DOGSPORT_TASK,
                SesameSportsRpcCall.categoryOf("mtop.alisports.club.goodsad.getAds"));
        assertEquals(MemberActionBudget.CAT_DOGSPORT_TASK,
                SesameSportsRpcCall.categoryOf("mtop.alisports.club.goodsad.report.click"));
        assertEquals(MemberActionBudget.CAT_DOGSPORT_HOME,
                SesameSportsRpcCall.categoryOf("mtop.alisports.play.common.pageroute"));
        assertEquals(MemberActionBudget.CAT_DOGSPORT_HOME,
                SesameSportsRpcCall.categoryOf("mtop.alisports.play.dog.common.obtainPlayState"));
        assertEquals(MemberActionBudget.CAT_DOGSPORT_HOME,
                SesameSportsRpcCall.categoryOf("mtop.alisports.play.dog.common.index"));
        assertEquals(MemberActionBudget.CAT_DOGSPORT_HOME,
                SesameSportsRpcCall.categoryOf("mtop.alisports.play.dog.common.refreshPoints"));
        assertEquals(MemberActionBudget.CAT_DOGSPORT_OTHER,
                SesameSportsRpcCall.categoryOf("mtop.unknown.api"));
        assertEquals(MemberActionBudget.CAT_DOGSPORT_OTHER, SesameSportsRpcCall.categoryOf(null));
    }

    @Test
    public void requestKeyCombinesMethodAndDetail() {
        assertEquals("api", SesameSportsRpcCall.requestKey("api", ""));
        assertEquals("api", SesameSportsRpcCall.requestKey("api", null));
        assertEquals("api|taskId=1", SesameSportsRpcCall.requestKey("api", "taskId=1"));
        assertEquals("api|taskId=1", SesameSportsRpcCall.requestKey("api", " taskId=1 "));
    }
}
