package io.github.daqinshihuang.sesame.model.task.rewardSupport;

import static org.junit.Assert.assertEquals;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class RewardSupportRequestAuditTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static final String P = "app/src/main/java/io/github/daqinshihuang/sesame/model/task/rewardSupport/";
    private static final String D = "app/src/main/java/io/github/daqinshihuang/sesame/model/task/dailyCash/";
    private static final String AM = "app/src/main/java/io/github/daqinshihuang/sesame/model/task/antMember/";
    private static final String T = "app/src/test/java/io/github/daqinshihuang/sesame/model/task/antMember/";
    private static final String TP = "app/src/test/java/io/github/daqinshihuang/sesame/model/task/rewardSupport/";

    private static final String[] RS_FILES = {
            "RewardSupportBudget.java", "RewardSupportRequestGate.java",
            "RewardSupportRpcCall.java", "IsolatedRewardTask.java",
            "RewardSupportRequestAudit.java"};

    private void copyFromRepo(String relative) throws Exception {
        // Gradle 单测工作目录是 app/，向上查找仓库根，避免静默复制空树。
        File src = null;
        File dir = new File("").getAbsoluteFile();
        while (dir != null) {
            File candidate = new File(dir, relative);
            if (candidate.isFile()) {
                src = candidate;
                break;
            }
            dir = dir.getParentFile();
        }
        if (src == null) {
            return;
        }
        File dst = new File(tmp.getRoot(), relative);
        dst.getParentFile().mkdirs();
        Files.copy(src.toPath(), dst.toPath());
    }

    private void write(String relative, String content) throws Exception {
        File file = new File(tmp.getRoot(), relative);
        file.getParentFile().mkdirs();
        Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    public void emptyBaselineFailsAllChecks() {
        List<RewardSupportRequestAudit.Check> checks =
                RewardSupportRequestAudit.run(tmp.getRoot().getAbsolutePath());
        int passed = 0;
        for (RewardSupportRequestAudit.Check check : checks) {
            if (check.pass) {
                passed++;
            }
        }
        assertEquals(0, passed);
        assertEquals(12, checks.size());
    }

    @Test
    public void patchedRewardSupportPassesAllChecks() throws Exception {
        copyFromRepo(AM + "MemberActionBudget.java");
        for (String name : RS_FILES) {
            copyFromRepo(P + name);
        }
        copyFromRepo(D + "DailyCash.java");
        copyFromRepo(T + "MemberActionBudgetTest.java");
        write(TP + "RewardSupportRequestAuditTest.java", "class RewardSupportRequestAuditTest {}\n");
        write(TP + "RewardSupportGateTest.java", "class RewardSupportGateTest {}\n");

        List<RewardSupportRequestAudit.Check> checks =
                RewardSupportRequestAudit.run(tmp.getRoot().getAbsolutePath());
        int passed = 0;
        StringBuilder failed = new StringBuilder();
        for (RewardSupportRequestAudit.Check check : checks) {
            if (check.pass) {
                passed++;
            } else {
                failed.append(check.name).append(" | ").append(check.detail).append('\n');
            }
        }
        assertEquals(failed.toString(), 12, passed);
        assertEquals(12, checks.size());
    }
}
