package io.github.daqinshihuang.sesame.model.base;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.List;

import org.junit.Test;

/**
 * 遗留直连请求审计测试：真实仓库应 9/9 通过。
 *
 * <p>这里直接审计工作区源码（只读），不做打补丁模拟：这些文件都是已存在的实现，
 * 审计目标就是防止后续改动把金豆与动物猜重新退回直连。
 */
public class ResidualRequestAuditTest {

    @Test
    public void realRepoPassesAllChecks() {
        List<ResidualRequestAudit.Check> checks = ResidualRequestAudit.run(findRepoRoot());
        StringBuilder failed = new StringBuilder();
        int passed = 0;
        for (ResidualRequestAudit.Check c : checks) {
            if (c.pass) {
                passed++;
            } else {
                failed.append("\n- ").append(c.name).append("：").append(c.detail);
            }
        }
        assertEquals(failed.toString(), 9, checks.size());
        assertEquals(failed.toString(), 9, passed);
        assertTrue(checks.size() >= 9);
    }

    /** Gradle 单测工作目录是 app/，向上查找仓库根。 */
    static String findRepoRoot() {
        File dir = new File("").getAbsoluteFile();
        while (dir != null) {
            if (new File(dir, "app/src/main/java").isDirectory()) {
                return dir.getAbsolutePath();
            }
            dir = dir.getParentFile();
        }
        return new File("").getAbsolutePath();
    }
}
