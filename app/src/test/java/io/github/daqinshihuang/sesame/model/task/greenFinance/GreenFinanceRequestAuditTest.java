package io.github.daqinshihuang.sesame.model.task.greenFinance;

import static org.junit.Assert.assertEquals;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class GreenFinanceRequestAuditTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static final String G = "app/src/main/java/io/github/daqinshihuang/sesame/model/task/greenFinance/";
    private static final String C = "app/src/main/java/io/github/daqinshihuang/sesame/model/common/rpcCall/";
    private static final String AM = "app/src/main/java/io/github/daqinshihuang/sesame/model/task/antMember/";
    private static final String T = "app/src/test/java/io/github/daqinshihuang/sesame/model/task/antMember/";
    private static final String TG = "app/src/test/java/io/github/daqinshihuang/sesame/model/task/greenFinance/";

    private void copyFromRepo(String relative) throws Exception {
        // Gradle 跑单测时工作目录是模块目录（app/）：从当前目录逐级向上找仓库根，
        // 否则会静默找不到文件、合成空树，用例变成「无论代码怎样都失败」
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
        List<GreenFinanceRequestAudit.Check> checks = GreenFinanceRequestAudit.run(tmp.getRoot().getAbsolutePath());
        int passed = 0;
        for (GreenFinanceRequestAudit.Check check : checks) {
            if (check.pass) {
                passed++;
            }
        }
        assertEquals(0, passed);
        assertEquals(12, checks.size());
    }

    @Test
    public void patchedTreePassesAllChecks() throws Exception {
        copyFromRepo(AM + "MemberActionBudget.java");
        copyFromRepo(C + "BasePromoTaskRpcCall.java");
        copyFromRepo(G + "GreenFinanceBudget.java");
        copyFromRepo(G + "GreenFinanceRequestGate.java");
        copyFromRepo(G + "GreenFinanceRpcCall.java");
        copyFromRepo(G + "GreenFinance.java");
        copyFromRepo(G + "GreenFinanceClock.java");
        copyFromRepo(G + "GreenFinanceHomeCache.java");
        copyFromRepo(G + "GreenFinanceResultPolicy.java");
        copyFromRepo(T + "MemberActionBudgetTest.java");
        write(TG + "GreenFinanceRequestAuditTest.java", "class GreenFinanceRequestAuditTest {}\n");
        write(TG + "GreenFinanceGateTest.java", "class GreenFinanceGateTest {}\n");

        List<GreenFinanceRequestAudit.Check> checks = GreenFinanceRequestAudit.run(tmp.getRoot().getAbsolutePath());
        int passed = 0;
        StringBuilder failed = new StringBuilder();
        for (GreenFinanceRequestAudit.Check check : checks) {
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
