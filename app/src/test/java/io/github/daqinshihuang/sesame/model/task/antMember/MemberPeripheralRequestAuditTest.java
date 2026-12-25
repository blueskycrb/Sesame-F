package io.github.daqinshihuang.sesame.model.task.antMember;

import static org.junit.Assert.assertEquals;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class MemberPeripheralRequestAuditTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static final String J = "app/src/main/java/io/github/daqinshihuang/sesame/model/task/antMember/";
    private static final String T = "app/src/test/java/io/github/daqinshihuang/sesame/model/task/antMember/";

    private static final String[] NEW_CATS = {
            "CAT_WELFARE_SIGN", "CAT_WELFARE_QUERY", "CAT_WELFARE_TASK",
            "CAT_MERCHANT_CHECK", "CAT_MERCHANT_SIGN", "CAT_MERCHANT_QUERY", "CAT_MERCHANT_ACTION",
            "CAT_INSURANCE_QUERY", "CAT_INSURANCE_ACTION",
            "CAT_YOUTH_QUERY", "CAT_YOUTH_ACTION",
            "CAT_PARCEL_QUERY", "CAT_PARCEL_ACTION"};

    private void write(String relative, String content) throws Exception {
        File file = new File(tmp.getRoot(), relative);
        file.getParentFile().mkdirs();
        Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    public void emptyBaselineFailsAllChecks() {
        List<MemberPeripheralRequestAudit.Check> checks =
                MemberPeripheralRequestAudit.run(tmp.getRoot().getAbsolutePath());
        int passed = 0;
        for (MemberPeripheralRequestAudit.Check check : checks) {
            if (check.pass) {
                passed++;
            }
        }
        assertEquals(0, passed);
        assertEquals(13, checks.size());
    }

    @Test
    public void patchedTreePassesAllChecks() throws Exception {
        StringBuilder budget = new StringBuilder("public final class MemberActionBudget {\n");
        for (String c : NEW_CATS) {
            budget.append("    public static final String ").append(c).append(" = \"").append(c).append("\";\n");
        }
        budget.append("    Map<String, Integer> defaultLimits() { Map<String, Integer> m = new LinkedHashMap<>();\n");
        for (String c : NEW_CATS) {
            budget.append("        m.put(").append(c).append(", 1);\n");
        }
        budget.append("        return m; }\n");
        budget.append("    public static String label(String category) { String cat = norm(category);\n");
        for (String c : NEW_CATS) {
            budget.append("        if (").append(c).append(".equals(cat)) { return \"x\"; }\n");
        }
        budget.append("        return cat; }\n}\n");
        write(J + "MemberActionBudget.java", budget.toString());

        write(J + "WelfareFund.java",
                "public class WelfareFund {\n"
                        + "    private static final MemberRequestGate GATE = new MemberRequestGate(\"welfareFund\",\n"
                        + "            new MemberActionPacer(80, 500L, 350L, 3), new MemberLoopGuard(80, 12, 3, 3, 3),\n"
                        + "            BaseAntMember::consumeBudget);\n"
                        + "    void run() {\n"
                        + "        GATE.beginRound();\n"
                        + "        if (GATE.isStopped() || !GATE.tryRequest(\"signIn\", 2)\n"
                        + "                || !GATE.consumeBudget(MemberActionBudget.CAT_WELFARE_SIGN)) {\n"
                        + "            return;\n"
                        + "        }\n"
                        + "        GATE.record(jo);\n"
                        + "        GATE.sleep();\n"
                        + "        if (GATE.isStopped() || !GATE.tryRequest(\"taskQuery\", 2)\n"
                        + "                || !GATE.consumeBudget(MemberActionBudget.CAT_WELFARE_QUERY)) {\n"
                        + "            return;\n"
                        + "        }\n"
                        + "        if (GATE.isStopped() || !GATE.tryRequest(\"task:\" + appletId + \":\" + stageCode, 2)\n"
                        + "                || !GATE.consumeBudget(MemberActionBudget.CAT_WELFARE_TASK)) {\n"
                        + "            return;\n"
                        + "        }\n"
                        + "    }\n"
                        + "    void runTasks() {\n"
                        + "        syncCandidates(list);\n"
                        + "            for (int i = 0; i < list.length(); i++) {\n"
                        + "                if (GATE.isStopped()) {\n"
                        + "                    break;\n"
                        + "                }\n"
                        + "            }\n"
                        + "        if (!GATE.isStopped()) {\n"
                        + "                    triggerTask(appletId, \"send\", title);\n"
                        + "        }\n"
                        + "    }\n"
                        + "}\n");

        write(J + "MerchantService.java",
                "public class MerchantService {\n"
                        + "    private static final MemberRequestGate GATE = new MemberRequestGate(\"merchantService\",\n"
                        + "            new MemberActionPacer(60, 1000L, 400L, 3), new MemberLoopGuard(60, 12, 3, 3, 3),\n"
                        + "            BaseAntMember::consumeBudget);\n"
                        + "    void entry() {\n"
                        + "        GATE.beginRound();\n"
                        + "        GATE.beginDayIfNeeded();\n"
                        + "    }\n"
                        + "    private static JSONObject rpc(String category, String key, int maxAttempts,\n"
                        + "                                  Supplier<String> call) {\n"
                        + "        if (GATE.isStopped() || !GATE.tryRequest(key, maxAttempts)\n"
                        + "                || !GATE.consumeBudget(category)) {\n"
                        + "            return null;\n"
                        + "        }\n"
                        + "        JSONObject jo = null;\n"
                        + "        String raw = call.get();\n"
                        + "        GATE.record(jo);\n"
                        + "        GATE.sleep();\n"
                        + "        MemberActionBudget.CAT_MERCHANT_CHECK.getClass();\n"
                        + "        MemberActionBudget.CAT_MERCHANT_SIGN.getClass();\n"
                        + "        MemberActionBudget.CAT_MERCHANT_QUERY.getClass();\n"
                        + "        MemberActionBudget.CAT_MERCHANT_ACTION.getClass();\n"
                        + "        return jo;\n"
                        + "    }\n"
                        + "    void tasks() {\n"
                        + "        String actionCode = getActionCode(task);\n"
                        + "        rpc(c, \"taskFinish:\" + bizId, 2, x);\n"
                        + "        rpc(c, \"taskReceive:\" + taskCode, 2, x);\n"
                        + "        rpc(c, \"produce:\" + actionCode, 12, x);\n"
                        + "        rpc(c, \"ballReceive:\" + ballId, 1, x);\n"
                        + "        rpc(c, \"kmdkSignUpQuery\", 5, x);\n"
                        + "        for (;;) {\n"
                        + "            if (GATE.isStopped()) {\n"
                        + "                    break;\n"
                        + "                }\n"
                        + "        }\n"
                        + "    }\n"
                        + "}\n");

        write(J + "AntInsurance.java",
                "public class AntInsurance {\n"
                        + "    private static final MemberRequestGate GATE = new MemberRequestGate(\"insurance\",\n"
                        + "            new MemberActionPacer(60, 500L, 350L, 3), new MemberLoopGuard(60, 12, 3, 3, 3),\n"
                        + "            BaseAntMember::consumeBudget);\n"
                        + "    void entry() {\n"
                        + "        GATE.beginRound();\n"
                        + "    }\n"
                        + "    private static JSONObject call(String category, String key, int maxAttempts,\n"
                        + "                                   ThrottleRetry.RawCall raw) {\n"
                        + "        if (GATE.isStopped() || !GATE.tryRequest(key, maxAttempts)\n"
                        + "                || !GATE.consumeBudget(category)) {\n"
                        + "            return null;\n"
                        + "        }\n"
                        + "        JSONObject jo = null;\n"
                        + "        jo = ThrottleRetry.call(TAG + \" \" + key, raw);\n"
                        + "        GATE.record(jo);\n"
                        + "        GATE.sleep();\n"
                        + "        MemberActionBudget.CAT_INSURANCE_QUERY.getClass();\n"
                        + "        MemberActionBudget.CAT_INSURANCE_ACTION.getClass();\n"
                        + "        return jo;\n"
                        + "    }\n"
                        + "    void gain() {\n"
                        + "        call(c, \"gainList\", 2, r);\n"
                        + "        call(c, \"gain\", 30, r);\n"
                        + "        call(c, \"lotteryNum\", 2, r);\n"
                        + "        call(c, \"beanSignQuery\", 2, r);\n"
                        + "        call(c, \"beanAccount\", 4, r);\n"
                        + "        call(c, \"beanDetail:\" + str, 2, r);\n"
                        + "        call(c, \"beanExchange:\" + str, 2, r);\n"
                        + "        while (itKeys.hasNext()) {\n"
                        + "                    if (GATE.isStopped()) {\n"
                        + "                        break;\n"
                        + "                    }\n"
                        + "        }\n"
                        + "        for (int i = 0; i < jSONArray.length(); i++) {\n"
                        + "                            if (GATE.isStopped()) {\n"
                        + "                                break;\n"
                        + "                            }\n"
                        + "        }\n"
                        + "    }\n"
                        + "}\n");

        write(J + "YouthPrivilege.java",
                "public class YouthPrivilege {\n"
                        + "    private static final MemberRequestGate GATE = new MemberRequestGate(\"youthPrivilege\",\n"
                        + "            new MemberActionPacer(60, 500L, 350L, 3), new MemberLoopGuard(60, 12, 3, 3, 3),\n"
                        + "            BaseAntMember::consumeBudget);\n"
                        + "    public static void runCheckInOnly() {\n"
                        + "        GATE.beginRound();\n"
                        + "    }\n"
                        + "    private void runInternal(boolean checkIn, boolean tasks, boolean draw) {\n"
                        + "        GATE.beginRound();\n"
                        + "    }\n"
                        + "    private JSONObject rpc(String prefix, String method, JSONObject payload) {\n"
                        + "        if (GATE.isStopped() || !GATE.tryRequest(method, maxAttemptsFor(method))\n"
                        + "                || !GATE.consumeBudget(categoryOf(method))) {\n"
                        + "            return null;\n"
                        + "        }\n"
                        + "        GATE.record(result);\n"
                        + "        GATE.sleep();\n"
                        + "        MemberResultPolicy.Outcome.RETRYABLE.getClass();\n"
                        + "        return null;\n"
                        + "    }\n"
                        + "    private static String categoryOf(String method) {\n"
                        + "        if (method != null && method.startsWith(\"query\")) {\n"
                        + "            return MemberActionBudget.CAT_YOUTH_QUERY;\n"
                        + "        }\n"
                        + "        return MemberActionBudget.CAT_YOUTH_ACTION;\n"
                        + "    }\n"
                        + "    private static int maxAttemptsFor(String method) {\n"
                        + "        if (\"queryTaskModel\".equals(method) || \"taskSignUp\".equals(method)) {\n"
                        + "            return 12;\n"
                        + "        }\n"
                        + "        return 3;\n"
                        + "    }\n"
                        + "    private void doCheckIn() {\n"
                        + "        if (GATE.isStopped()) {\n"
                        + "            return;\n"
                        + "        }\n"
                        + "    }\n"
                        + "    private void doYouthTasks() {\n"
                        + "        for (int round = 1; round <= 3; round++) {\n"
                        + "            if (GATE.isStopped()) {\n"
                        + "                break;\n"
                        + "            }\n"
                        + "        }\n"
                        + "        for (JSONObject task : tasks) {\n"
                        + "                if (GATE.isStopped()) {\n"
                        + "                    break;\n"
                        + "                }\n"
                        + "        }\n"
                        + "        if (!GATE.isStopped() && handleFeeds(response)) {\n"
                        + "        }\n"
                        + "    }\n"
                        + "    private void doMultiDraws() {\n"
                        + "        if (GATE.isStopped()) {\n"
                        + "            return;\n"
                        + "        }\n"
                        + "        Status.flagToday(FLAG_MULTI_DRAWS);\n"
                        + "    }\n"
                        + "}\n");

        write(J + "ParcelJourney.java",
                "public class ParcelJourney {\n"
                        + "    private static final MemberRequestGate GATE = new MemberRequestGate(\"parcelJourney\",\n"
                        + "            new MemberActionPacer(90, 700L, 350L, 3), new MemberLoopGuard(90, 24, 3, 3, 3),\n"
                        + "            BaseAntMember::consumeBudget);\n"
                        + "    private static int maxAttemptsFor(String method) {\n"
                        + "        if (RPC_BOARD_QUERY_LATEST.equals(method) || RPC_BOARD_ROLL.equals(method)) {\n"
                        + "            return 24;\n"
                        + "        }\n"
                        + "        if (RPC_TRIGGER.equals(method)) {\n"
                        + "            return 40;\n"
                        + "        }\n"
                        + "        return 6;\n"
                        + "    }\n"
                        + "    private static String categoryOf(String method) {\n"
                        + "        return MemberActionBudget.CAT_PARCEL_QUERY;\n"
                        + "    }\n"
                        + "    private static String more() {\n"
                        + "        return MemberActionBudget.CAT_PARCEL_ACTION;\n"
                        + "    }\n"
                        + "    private void runInternal() {\n"
                        + "        GATE.beginRound();\n"
                        + "        TimeUtil.sleep(REWARD_SETTLE_WAIT);\n"
                        + "    }\n"
                        + "    private JSONObject rpc(String method, JSONObject requestData) {\n"
                        + "        if (GATE.isStopped() || !GATE.tryRequest(method, maxAttemptsFor(method))\n"
                        + "                || !GATE.consumeBudget(categoryOf(method))) {\n"
                        + "            return null;\n"
                        + "        }\n"
                        + "        GATE.record(response);\n"
                        + "        GATE.sleep();\n"
                        + "        MemberResultPolicy.Outcome.RETRYABLE.getClass();\n"
                        + "        return null;\n"
                        + "    }\n"
                        + "    private void claimAll() {\n"
                        + "        for (int retry = 2; retry <= 3; retry++) {\n"
                        + "            if (GATE.isStopped()) {\n"
                        + "                break;\n"
                        + "            }\n"
                        + "            int pendingAfter = queryPendingTaskRewardAmount();\n"
                        + "        }\n"
                        + "    }\n"
                        + "    private boolean doBoardGame() {\n"
                        + "        for (int round = 0; round < 20; round++) {\n"
                        + "            if (GATE.isStopped()) {\n"
                        + "                break;\n"
                        + "            }\n"
                        + "        }\n"
                        + "        return true;\n"
                        + "    }\n"
                        + "    private boolean signupBestRedPacket(Set<String> handledTaskIds) {\n"
                        + "        if (GATE.isStopped()) {\n"
                        + "            return false;\n"
                        + "        }\n"
                        + "        return true;\n"
                        + "    }\n"
                        + "    private boolean grantBoardReward(String orderId) {\n"
                        + "        if (GATE.isStopped()) {\n"
                        + "            return false;\n"
                        + "        }\n"
                        + "        return true;\n"
                        + "    }\n"
                        + "    private boolean doPromoTasks() {\n"
                        + "        for (int i = 0; i < list.length(); i++) {\n"
                        + "            if (GATE.isStopped()) {\n"
                        + "                break;\n"
                        + "            }\n"
                        + "            JSONObject task = list.optJSONObject(i);\n"
                        + "            continue;\n"
                        + "        }\n"
                        + "        return true;\n"
                        + "    }\n"
                        + "}\n");

        StringBuilder budgetTest = new StringBuilder("public class MemberActionBudgetTest {\n");
        for (String c : NEW_CATS) {
            budgetTest.append("    MemberActionBudget.").append(c).append(".getClass();\n");
        }
        budgetTest.append("}\n");
        write(T + "MemberActionBudgetTest.java", budgetTest.toString());
        write(T + "MemberPeripheralRequestAuditTest.java", "public class MemberPeripheralRequestAuditTest {}\n");

        List<MemberPeripheralRequestAudit.Check> checks =
                MemberPeripheralRequestAudit.run(tmp.getRoot().getAbsolutePath());
        int passed = 0;
        StringBuilder failed = new StringBuilder();
        for (MemberPeripheralRequestAudit.Check check : checks) {
            if (check.pass) {
                passed++;
            } else {
                failed.append("\n").append(check.name).append(" :: ").append(check.detail);
            }
        }
        assertEquals("failed:" + failed, 13, passed);
    }

    @Test
    public void commentSleepDoesNotAffectPacingCheck() {
        assertEquals("\nx = 1;",
                MemberPeripheralRequestAudit.stripComments("// TimeUtil.sleep(500);\nx = 1;"));
        assertEquals("x = 1; ", MemberPeripheralRequestAudit.stripComments("x = 1; /* TimeUtil.sleep(800); */"));
    }
}
