package io.github.daqinshihuang.sesame.model.task.plantingFlowers;

import static org.junit.Assert.assertEquals;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class PlantingFlowersRequestAuditTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static final String P = "app/src/main/java/io/github/daqinshihuang/sesame/model/task/plantingFlowers/";
    private static final String AM = "app/src/main/java/io/github/daqinshihuang/sesame/model/task/antMember/";
    private static final String T = "app/src/test/java/io/github/daqinshihuang/sesame/model/task/antMember/";
    private static final String TP = "app/src/test/java/io/github/daqinshihuang/sesame/model/task/plantingFlowers/";

    private static final String[] PF_FILES = {
            "PlantingFlowersBudget.java", "PlantingFlowersRequestGate.java",
            "PlantingFlowersRpcCall.java", "PlantingFlowers.java", "PlantingFlowersRequestAudit.java"};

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
        List<PlantingFlowersRequestAudit.Check> checks =
                PlantingFlowersRequestAudit.run(tmp.getRoot().getAbsolutePath());
        int passed = 0;
        for (PlantingFlowersRequestAudit.Check check : checks) {
            if (check.pass) {
                passed++;
            }
        }
        assertEquals(0, passed);
        assertEquals(12, checks.size());
    }

    @Test
    public void patchedPlantingFlowersPassesAllChecks() throws Exception {
        copyFromRepo(AM + "MemberActionBudget.java");
        for (String name : PF_FILES) {
            copyFromRepo(P + name);
        }
        copyFromRepo(T + "MemberActionBudgetTest.java");
        write(TP + "PlantingFlowersRequestAuditTest.java", "class PlantingFlowersRequestAuditTest {}\n");
        write(TP + "PlantingFlowersGateTest.java", "class PlantingFlowersGateTest {}\n");

        List<PlantingFlowersRequestAudit.Check> checks =
                PlantingFlowersRequestAudit.run(tmp.getRoot().getAbsolutePath());
        int passed = 0;
        StringBuilder failed = new StringBuilder();
        for (PlantingFlowersRequestAudit.Check check : checks) {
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
