package io.github.daqinshihuang.sesame.model.task.readingDada;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;

public class ReadingDadaGateTest {

    @Test
    public void resultClassificationKeepsReadingDadaSemantics() {
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                ReadingDadaRequestGate.classify("{\"resultCode\":\"200\"}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                ReadingDadaRequestGate.classify("{\"success\":true}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                ReadingDadaRequestGate.classify("{\"resultCode\":\"1009\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                ReadingDadaRequestGate.classify("{\"memo\":\"操作频繁\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                ReadingDadaRequestGate.classify("{\"memo\":\"已达上限\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                ReadingDadaRequestGate.classify("{\"memo\":\"已答过\"}"));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                ReadingDadaRequestGate.classify("{\"code\":\"102\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNSUPPORTED,
                ReadingDadaRequestGate.classify("{\"resultCode\":\"400000040\"}"));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                ReadingDadaRequestGate.classify("{\"resultCode\":\"1004\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                ReadingDadaRequestGate.classify("{\"serverGuardReplay\":true,\"resultCode\":\"1009\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                ReadingDadaRequestGate.classify("{}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                ReadingDadaRequestGate.classify((String) null));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                ReadingDadaRequestGate.classify("  "));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                ReadingDadaRequestGate.classify("not-json"));
    }

    @Test
    public void sameKeyAttemptsFollowCategory() {
        assertEquals(4, ReadingDadaRequestGate.maxAttemptsFor(MemberActionBudget.CAT_RD_QUESTION));
        assertEquals(3, ReadingDadaRequestGate.maxAttemptsFor(MemberActionBudget.CAT_RD_ANSWER));
        assertEquals(6, ReadingDadaRequestGate.maxAttemptsFor(MemberActionBudget.CAT_RD_OTHER));
    }

    @Test
    public void categoryMappingCoversReadingDadaEndpoints() {
        assertEquals(MemberActionBudget.CAT_RD_QUESTION,
                ReadingDadaRpcCall.categoryOf("com.alipay.reading.game.dada.openDailyAnswer.getQuestion",
                        "[{\"activityId\":\"a1\"}]"));
        assertEquals(MemberActionBudget.CAT_RD_ANSWER,
                ReadingDadaRpcCall.categoryOf("com.alipay.reading.game.dada.openDailyAnswer.submitAnswer",
                        "[{\"activityId\":\"a1\"}]"));
        assertEquals(MemberActionBudget.CAT_RD_OTHER,
                ReadingDadaRpcCall.categoryOf("com.alipay.reading.game.dada.other", "[]"));
    }

    @Test
    public void requestKeyCarriesQuestionAndActivity() {
        assertEquals("api|questionId=q1",
                ReadingDadaRpcCall.requestKey("api",
                        "[{\"activityId\":\"a1\",\"questionId\":\"q1\"}]"));
        assertEquals("api|activityId=a1",
                ReadingDadaRpcCall.requestKey("api", "{\"activityId\":\"a1\"}"));
        assertEquals("api", ReadingDadaRpcCall.requestKey("api", "not-json"));
    }
}
