package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class CaptureHardeningAuditTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static final String J = "app/src/main/java/io/github/daqinshihuang/sesame/";

    private void write(String relative, String content) throws Exception {
        File file = new File(tmp.getRoot(), relative);
        file.getParentFile().mkdirs();
        Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    public void patchedTreePassesAllChecks() throws Exception {
        write(J + "ui/settings/CapturePolicy.java",
                "public final class CapturePolicy {\n"
                + "    public static final String[] BLACKLIST_HOSTS = {};\n"
                + "    public static final String[] STATIC_SUFFIXES = {};\n"
                + "    public static boolean enabled(boolean a, boolean b, boolean c) { return false; }\n"
                + "    public static boolean isHttpUrl(String u) { return false; }\n"
                + "    public static boolean isWsUrl(String u) { return false; }\n"
                + "    public static boolean isAnyUrl(String u) { return false; }\n"
                + "    public static String maskSensitiveHeader(String k, String v) { return v; }\n"
                + "    public static String clipRecord(String s) { return s; }\n"
                + "    public static boolean isPendingExpired(long a, long b) { return false; }\n"
                + "    public static boolean canParseJson(int a, int b) { return false; }\n"
                + "    public static String installFailureText(String a, String b) { return a; }\n"
                + "    public static String installSummaryText(int a, int b) { return a + \"/\" + b; }\n"
                + "    public static String jsNetHook() { return \"navigator.sendBeacon\"; }\n"
                + "    public static final class RateLimiter { RateLimiter(int a, long b) {} boolean tryAcquire(long t) { return true; } }\n"
                + "}\n");
        write(J + "util/Log.java",
                "public class Log { void capture(String s) { CapturePolicy.enabled(true, false, false); } }\n");
        write(J + "hook/ApplicationHook.java",
                "class ApplicationHook { boolean miniDebugEnabled() { return CapturePolicy.enabled(true, false, false); } }\n");
        write(J + "hook/MiniProgramCaptureHook.java",
                "class MiniProgramCaptureHook {\n"
                + "    String JS_NET_HOOK = CapturePolicy.jsNetHook();\n"
                + "    boolean isGameHttpUrl(String u) { return CapturePolicy.isHttpUrl(u); }\n"
                + "    boolean isGameWsUrl(String u) { return CapturePolicy.isWsUrl(u); }\n"
                + "    boolean isGameAnyUrl(String u) { return CapturePolicy.isAnyUrl(u); }\n"
                + "    void a() { CapturePolicy.maskSensitiveHeader(\"k\", \"v\"); CapturePolicy.maskSensitiveHeader(\"k2\", \"v\"); }\n"
                + "    void b() { new CapturePolicy.RateLimiter(1, 1); RECORD_LIMITER.tryAcquire(1L); CapturePolicy.clipRecord(\"x\"); }\n"
                + "    void c() { CapturePolicy.isPendingExpired(1L, 2L); CapturePolicy.isPendingExpired(3L, 4L); }\n"
                + "    void d() { CapturePolicy.canParseJson(1, 2); }\n"
                + "    void e() { CapturePolicy.installFailureText(\"x\", \"y\"); CapturePolicy.installSummaryText(1, 2); }\n"
                + "}\n");
        write(J + "data/AppConfig.java", "class AppConfig { void ok() {} }\n");

        List<CaptureHardeningAudit.Check> checks = CaptureHardeningAudit.run(tmp.getRoot().getAbsolutePath());
        assertEquals(12, checks.size());
        for (CaptureHardeningAudit.Check check : checks) {
            assertTrue("应通过：" + check.name, check.pass);
        }
    }

    @Test
    public void baselineFailsHardeningChecks() throws Exception {
        write(J + "util/Log.java",
                "public class Log { boolean enabled = a || (b && c); }\n");
        write(J + "hook/ApplicationHook.java",
                "class ApplicationHook { boolean miniDebugEnabled() { return a || (b && c); } }\n");
        write(J + "hook/MiniProgramCaptureHook.java",
                "class MiniProgramCaptureHook {\n"
                + "    String[] HOST_BLACKLIST = {};\n"
                + "    String[] STATIC_SUFFIX = {};\n"
                + "    void e() { Log.debug(\"增强抓包hook安装失败[\" + name + \"]: \" + msg); }\n"
                + "}\n");
        write(J + "data/AppConfig.java", "class AppConfig { void ok() {} }\n");

        List<CaptureHardeningAudit.Check> checks = CaptureHardeningAudit.run(tmp.getRoot().getAbsolutePath());
        assertEquals(12, checks.size());
        int passed = 0;
        for (CaptureHardeningAudit.Check check : checks) {
            if (check.pass) passed++;
        }
        assertEquals(1, passed); // 仅 Z2 裸调回归项通过
        assertFalse(checks.get(10).pass);
    }
}
