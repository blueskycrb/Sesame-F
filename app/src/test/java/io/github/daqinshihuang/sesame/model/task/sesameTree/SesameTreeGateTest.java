package io.github.daqinshihuang.sesame.model.task.sesameTree;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;

public class SesameTreeGateTest {

    /** 净化点击是同一个 key 连点：同 key 尝试上限必须覆盖每日额度，否则会被提前截断。 */
    @Test
    public void cleanClickAttemptsCoverDailyBudget() {
        int limit = MemberActionBudget.defaultLimits().get(MemberActionBudget.CAT_SESAME_TREE);
        assertEquals(100, limit);
        assertTrue(SesameTreeRequestGate.maxAttemptsFor(MemberActionBudget.CAT_SESAME_TREE) >= limit);
    }

    /** 任务与领奖仍是逐条请求，同 key 上限保持 30，避免单条任务占满整轮。 */
    @Test
    public void taskAttemptsStayBounded() {
        assertEquals(30, SesameTreeRequestGate.maxAttemptsFor(MemberActionBudget.CAT_SESAME_TASK));
        assertEquals(30, SesameTreeRequestGate.maxAttemptsFor(MemberActionBudget.CAT_SESAME_CLAIM));
    }

    /** 净化点击不再与芝麻粒领取共用分类，领奖分类保持 20 上限。 */
    @Test
    public void cleanBudgetSeparatedFromClaim() {
        assertEquals(20, (int) MemberActionBudget.defaultLimits().get(MemberActionBudget.CAT_SESAME_CLAIM));
        assertEquals("sesame.tree", MemberActionBudget.CAT_SESAME_TREE);
        assertEquals("芝麻树净化", MemberActionBudget.label(MemberActionBudget.CAT_SESAME_TREE));
    }

    /** 结果分级沿用共享策略：风控不重试、成功可继续。 */
    @Test
    public void resultClassificationUsesSharedPolicy() throws Exception {
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                SesameTreeRequestGate.classify(new org.json.JSONObject("{\"resultCode\":\"1009\"}")));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                SesameTreeRequestGate.classify(new org.json.JSONObject("{\"success\":true}")));
    }
}
