package io.github.daqinshihuang.sesame.model.base;

import static org.junit.Assert.assertEquals;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class ReviewSupplementAuditTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static final String P = "app/src/main/java/io/github/daqinshihuang/sesame/model/base/";
    private static final String SP = "app/src/main/java/io/github/daqinshihuang/sesame/model/task/sesameSports/";
    private static final String AM = "app/src/main/java/io/github/daqinshihuang/sesame/model/task/antMember/";
    private static final String TP = "app/src/test/java/io/github/daqinshihuang/sesame/model/base/";
    private static final String TA = "app/src/test/java/io/github/daqinshihuang/sesame/model/task/antMember/";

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
        List<ReviewSupplementAudit.Check> checks =
                ReviewSupplementAudit.run(tmp.getRoot().getAbsolutePath());
        int passed = 0;
        for (ReviewSupplementAudit.Check check : checks) {
            if (check.pass) {
                passed++;
            }
        }
        assertEquals(0, passed);
        assertEquals(13, checks.size());
    }

    @Test
    public void patchedTreePassesAllChecks() throws Exception {
        copyFromRepo(AM + "MemberActionBudget.java");
        copyFromRepo(P + "GameTaskCompleterBudget.java");
        copyFromRepo(P + "GameTaskCompleterRequestGate.java");
        copyFromRepo(P + "GameTaskCompleterRpcCall.java");
        copyFromRepo(P + "GameTaskCompleter.java");
        copyFromRepo(SP + "SesameSportsRpcCall.java");
        copyFromRepo(SP + "SesameSportsNative.java");
        copyFromRepo(AM + "MemberPointLedgerRequestGate.java");
        copyFromRepo(AM + "MemberPointLedgerRpcCall.java");
        copyFromRepo(AM + "MemberPointLedger.java");
        copyFromRepo(AM + "AntMember.java");
        copyFromRepo(TA + "MemberActionBudgetTest.java");
        copyFromRepo("app/src/main/java/io/github/daqinshihuang/sesame/model/task/antGame/GameTask.java");
        copyFromRepo("app/src/main/java/io/github/daqinshihuang/sesame/model/task/antGame/MiniGameVendorReporter.java");
        write(TP + "GameTaskCompleterGateTest.java", "class GameTaskCompleterGateTest {}\n");
        write(TP + "ReviewSupplementAuditTest.java", "class ReviewSupplementAuditTest {}\n");

        List<ReviewSupplementAudit.Check> checks =
                ReviewSupplementAudit.run(tmp.getRoot().getAbsolutePath());
        int passed = 0;
        StringBuilder failed = new StringBuilder();
        for (ReviewSupplementAudit.Check check : checks) {
            if (check.pass) {
                passed++;
            } else {
                failed.append(check.name).append(" | ").append(check.detail).append('\n');
            }
        }
        assertEquals(failed.toString(), 13, passed);
        assertEquals(13, checks.size());
    }
}
