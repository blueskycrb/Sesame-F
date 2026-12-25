package io.github.daqinshihuang.sesame.model.task.antGame;

import static org.junit.Assert.assertEquals;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class GameReportRequestAuditTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static final String J = "app/src/main/java/io/github/daqinshihuang/sesame/model/task/antGame/";
    private static final String U = "app/src/main/java/io/github/daqinshihuang/sesame/util/";

    private void write(String relative, String content) throws Exception {
        File file = new File(tmp.getRoot(), relative);
        file.getParentFile().mkdirs();
        Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    public void emptyBaselineFailsAllChecks() {
        List<GameReportRequestAudit.Check> checks = GameReportRequestAudit.run(tmp.getRoot().getAbsolutePath());
        int passed = 0;
        for (GameReportRequestAudit.Check check : checks) {
            if (check.pass) passed++;
        }
        assertEquals(0, passed);
        assertEquals(8, checks.size());
    }

    @Test
    public void patchedTreePassesAllChecks() throws Exception {
        write(J + "GameReportBudget.java",
                "class GameReportBudget {\n"
                        + "  static final int DEFAULT_PER_GAME_DAILY = 40, DEFAULT_GLOBAL_DAILY = 200;\n"
                        + "  static final long DEFAULT_MIN_INTERVAL_MS = 1200L;\n"
                        + "  public synchronized boolean tryConsume(String id, long n) { return true; }\n"
                        + "  public synchronized long delayBefore(String id, long n) { return 0; }\n"
                        + "  public synchronized void markRequest(String id, long n) {}\n"
                        + "  public synchronized void roll(long nowMillis) {}\n"
                        + "}\n");
        write(J + "GameReportPacer.java",
                "class GameReportPacer {\n"
                        + "  public synchronized boolean allows(String id, long n) { return true; }\n"
                        + "  public synchronized void record(String id, GameReportResultPolicy.Outcome o, long n) {}\n"
                        + "  static long randomDelayMs(java.util.Random r, int a, int b) { return 0; }\n"
                        + "}\n");
        write(J + "GameTask.java",
                "class GameTask {\n"
                        + "  private static final Random RANDOM = new Random();\n"
                        + "  private static GameReportBudget budget() {\n"
                        + "    String f = \"game_report_budget.json\";\n"
                        + "    FileUtil.getUserConfigDirectoryFile(key);\n"
                        + "    key.equals(budgetUid);\n"
                        + "    return null;\n"
                        + "  }\n"
                        + "  public static GameReportResultPolicy.Outcome reportGameEventRpc() { return null; }\n"
                        + "  void report() {\n"
                        + "    budget().tryConsume(appId, now);\n"
                        + "    budget().tryConsume(appId, now);\n"
                        + "    budget().delayBefore(appId, now);\n"
                        + "    budget().delayBefore(appId, now);\n"
                        + "    budget().markRequest(appId, now);\n"
                        + "    budget().markRequest(appId, now);\n"
                        + "    PACER.allows(appId, now);\n"
                        + "    PACER.allows(appId, now);\n"
                        + "    PACER.record(appId, o, now);\n"
                        + "    PACER.record(appId, o, now);\n"
                        + "    GameReportPacer.randomDelayMs(RANDOM, 1000, 3000);\n"
                        + "    Log.record(\"今日上报已达上限\");\n"
                        + "    Log.record(\"连续失败熔断中\");\n"
                        + "  }\n"
                        + "}\n");
        write(J + "GameSpecPlayer.java",
                "class GameSpecPlayer {\n"
                        + "  private static final Random RANDOM = new Random();\n"
                        + "  private static final GameReportPacer PACER = new GameReportPacer();\n"
                        + "  void f() {\n"
                        + "    PACER.allows(spec.appId, now);\n"
                        + "    PACER.record(spec.appId, o, now);\n"
                        + "    budget().tryConsume(spec.appId, now);\n"
                        + "    budget().delayBefore(spec.appId, now);\n"
                        + "    budget().markRequest(spec.appId, now);\n"
                        + "    Log.record(\"今日上报已达上限\");\n"
                        + "    Log.record(\"连续失败熔断中\");\n"
                        + "  }\n"
                        + "}\n");
        write(U + "GameEventReporter.java",
                "class GameEventReporter {\n"
                        + "  void report() { GameTask.reportGameEventRpc(appId, method, data); }\n"
                        + "}\n");

        List<GameReportRequestAudit.Check> checks = GameReportRequestAudit.run(tmp.getRoot().getAbsolutePath());
        int passed = 0;
        for (GameReportRequestAudit.Check check : checks) {
            if (check.pass) passed++;
        }
        assertEquals(8, passed);
    }
}
