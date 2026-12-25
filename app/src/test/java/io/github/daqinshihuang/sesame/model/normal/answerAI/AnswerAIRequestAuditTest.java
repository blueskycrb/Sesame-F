package io.github.daqinshihuang.sesame.model.normal.answerAI;

import static org.junit.Assert.assertEquals;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class AnswerAIRequestAuditTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static final String J = "app/src/main/java/io/github/daqinshihuang/sesame/model/normal/answerAI/";

    private void write(String relative, String content) throws Exception {
        File file = new File(tmp.getRoot(), relative);
        file.getParentFile().mkdirs();
        Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    public void emptyBaselineFailsAllChecks() {
        List<AnswerAIRequestAudit.Check> checks = AnswerAIRequestAudit.run(tmp.getRoot().getAbsolutePath());
        int passed = 0;
        for (AnswerAIRequestAudit.Check check : checks) {
            if (check.pass) passed++;
        }
        assertEquals(0, passed);
        assertEquals(9, checks.size());
    }

    @Test
    public void patchedTreePassesAllChecks() throws Exception {
        write(J + "AnswerAIBudget.java",
                "class AnswerAIBudget {\n"
                        + "  static final String CAT_AI_CUSTOM=\"ai.custom\", CAT_AI_TONGYI=\"ai.tongyi\","
                        + " CAT_AI_GEMINI=\"ai.gemini\", CAT_BAIDU=\"baidu\", CAT_COMMAND=\"command\";\n"
                        + "  public synchronized boolean tryConsume(String c, long n) { return true; }\n"
                        + "  public synchronized long delayBefore(String c, long n) { return 0; }\n"
                        + "  public synchronized void markRequest(String c, long n) {}\n"
                        + "}\n");
        write(J + "AnswerAIProviderRouter.java",
                "class AnswerAIProviderRouter {\n"
                        + "  enum Channel { LIBRARY, CACHE, AI, BAIDU, FIRST_OPTION }\n"
                        + "  public static List<Channel> plan(boolean libraryHit, boolean cacheHit, boolean aiUsable, boolean baiduUsable) { return null; }\n"
                        + "  public synchronized boolean allows(String provider, long nowMillis) { return true; }\n"
                        + "  public synchronized void record(String provider, AnswerAIResultPolicy.Outcome outcome, long nowMillis) {}\n"
                        + "  void resetAll() {}\n"
                        + "}\n");
        write(J + "AnswerAIMetrics.java",
                "class AnswerAIMetrics { public synchronized String summary() { return \"\"; } void record(String p, boolean s, long c) {} }\n");
        write(J + "AnswerAI.java",
                "class AnswerAI {\n"
                        + "  private static AnswerAIBudget budget() { return null; }\n"
                        + "  void f() {\n"
                        + "    File f = new File(FileUtil.MAIN_DIRECTORY_FILE, \"answer_ai_budget.json\");\n"
                        + "    AnswerAIBudget.Store s = null;\n"
                        + "    budget().tryConsume(\"a\", 1);\n"
                        + "    budget().tryConsume(\"b\", 1);\n"
                        + "    budget().tryConsume(AnswerAIBudget.CAT_COMMAND, 1);\n"
                        + "    budget().delayBefore(\"a\", 1);\n"
                        + "    budget().delayBefore(\"b\", 1);\n"
                        + "    budget().markRequest(\"a\", 1);\n"
                        + "    budget().markRequest(\"b\", 1);\n"
                        + "    AnswerAIProviderRouter.plan(libraryHit, cacheHit, aiUsable, true);\n"
                        + "    for (AnswerAIProviderRouter.Channel channel : x) {}\n"
                        + "    router.allows(provider, now);\n"
                        + "    router.record(provider, a, now);\n"
                        + "    router.record(provider, b, now);\n"
                        + "    router.record(provider, c, now);\n"
                        + "    router.resetAll();\n"
                        + "    metrics.record(\"ai\", true, 0);\n"
                        + "    metrics.skip(\"ai\", \"circuit\");\n"
                        + "    metrics.skip(\"ai\", \"budget\");\n"
                        + "    metrics.skip(\"baidu\", \"budget\");\n"
                        + "    metrics.skip(\"command\", \"budget\");\n"
                        + "    Log.record(metrics.summary());\n"
                        + "    if (!answerStr.isEmpty()) {\n"
                        + "                answerCache.put(question, answerList, answerStr, now);\n"
                        + "    }\n"
                        + "    return \"\";\n"
                        + "  }\n"
                        + "}\n");
        write(J + "AnswerAIInterface.java",
                "interface AnswerAIInterface {\n"
                        + "  default AnswerAIResultPolicy.Outcome lastOutcome() { return null; }\n"
                        + "}\n");
        write(J + "CustomAI.java",
                "class CustomAI {\n"
                        + "  void f() {\n"
                        + "    if (!AnswerAIResultPolicy.isRetryable(outcome)) {}\n"
                        + "    AnswerAIResultPolicy.retryDelayMs(attempt, outcome);\n"
                        + "    AnswerAIResultPolicy.safeLog(text, token, 1);\n"
                        + "  }\n"
                        + "}\n");
        write(J + "TongyiAI.java",
                "class TongyiAI { void f() { lastOutcome = AnswerAIResultPolicy.classifyHttp(response.code()); } }\n");
        write(J + "GeminiAI.java",
                "class GeminiAI { void f() { lastOutcome = AnswerAIResultPolicy.classifyHttp(response.code()); } }\n");

        List<AnswerAIRequestAudit.Check> checks = AnswerAIRequestAudit.run(tmp.getRoot().getAbsolutePath());
        int passed = 0;
        for (AnswerAIRequestAudit.Check check : checks) {
            if (check.pass) passed++;
        }
        assertEquals(9, passed);
    }
}
