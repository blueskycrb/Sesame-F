package io.github.daqinshihuang.sesame.model.task.other;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;

public class OtherTaskGateTest {

    private static final String API = "alipay.imasp.program.programInvoke";

    private static String body(String componentKey) {
        return "[{\"channel\":\"jiaofei_card_promo\",\"components\":{\"" + componentKey
                + "\":{\"channel\":\"jiaofei_card_promo\",\"code\":\"c1\"}},\"source\":\"jiaofei\"}]";
    }

    @Test
    public void resultClassificationKeepsOtherTaskSemantics() {
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                OtherTaskRequestGate.classify("{\"success\":true}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                OtherTaskRequestGate.classify("{\"resultCode\":\"200\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                OtherTaskRequestGate.classify("{\"resultCode\":\"1009\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                OtherTaskRequestGate.classify("{\"memo\":\"人气太旺\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                OtherTaskRequestGate.classify("{\"memo\":\"已达上限\"}"));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                OtherTaskRequestGate.classify("{\"code\":\"102\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNSUPPORTED,
                OtherTaskRequestGate.classify("{\"resultCode\":\"400000040\"}"));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                OtherTaskRequestGate.classify("{\"memo\":\"活动已结束\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                OtherTaskRequestGate.classify("{\"serverGuardReplay\":true,\"resultCode\":\"1009\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                OtherTaskRequestGate.classify("{}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                OtherTaskRequestGate.classify((String) null));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                OtherTaskRequestGate.classify("  "));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                OtherTaskRequestGate.classify("not-json"));
    }

    @Test
    public void sameKeyAttemptsFollowCategory() {
        assertEquals(12, OtherTaskRequestGate.maxAttemptsFor(MemberActionBudget.CAT_OTHER_HAOJIA_TASK_APPLY));
        assertEquals(3, OtherTaskRequestGate.maxAttemptsFor(MemberActionBudget.CAT_OTHER_HAOJIA_SIGN));
        assertEquals(4, OtherTaskRequestGate.maxAttemptsFor(MemberActionBudget.CAT_OTHER_HAOJIA_SIGN_QUERY));
        assertEquals(4, OtherTaskRequestGate.maxAttemptsFor(MemberActionBudget.CAT_OTHER_HAOJIA_TASK_QUERY));
        assertEquals(6, OtherTaskRequestGate.maxAttemptsFor(MemberActionBudget.CAT_OTHER_OTHER));
    }

    @Test
    public void categoryMappingCoversHaoJiaEndpoints() {
        assertEquals(MemberActionBudget.CAT_OTHER_HAOJIA_SIGN_QUERY,
                OtherTaskRpcCall.categoryOf(API,
                        body("independent_component_sign_in_00966139_independent_component_sign_in_recall")));
        assertEquals(MemberActionBudget.CAT_OTHER_HAOJIA_SIGN,
                OtherTaskRpcCall.categoryOf(API,
                        body("independent_component_sign_in_00966139_independent_component_sign_in")));
        assertEquals(MemberActionBudget.CAT_OTHER_HAOJIA_TASK_QUERY,
                OtherTaskRpcCall.categoryOf(API,
                        body("independent_component_task_reward_00793835_independent_component_task_reward_query")));
        assertEquals(MemberActionBudget.CAT_OTHER_HAOJIA_TASK_APPLY,
                OtherTaskRpcCall.categoryOf(API,
                        body("independent_component_task_reward_00793835_independent_component_task_reward_apply")));
        assertEquals(MemberActionBudget.CAT_OTHER_OTHER,
                OtherTaskRpcCall.categoryOf("unknown.api", "[]"));
        assertEquals(MemberActionBudget.CAT_OTHER_OTHER,
                OtherTaskRpcCall.categoryOf(API, body("other_component")));
    }

    @Test
    public void requestKeyCarriesComponentAndCode() {
        assertEquals(API + "|independent_component_task_reward_00793835_independent_component_task_reward_apply:c1",
                OtherTaskRpcCall.requestKey(API,
                        body("independent_component_task_reward_00793835_independent_component_task_reward_apply")));
        assertEquals(API, OtherTaskRpcCall.requestKey(API, "not-json"));
    }
}
