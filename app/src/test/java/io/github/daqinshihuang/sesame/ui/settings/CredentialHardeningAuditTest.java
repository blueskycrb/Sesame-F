package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class CredentialHardeningAuditTest {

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
        write(J + "ui/settings/CredentialPolicy.java",
                "public final class CredentialPolicy {\n"
                + "    static boolean isHostMatch(String u, String h) { return false; }\n"
                + "    static String header(java.util.Map<String,String> m, String n) { return null; }\n"
                + "    static boolean isValidValue(String n, String v) { return false; }\n"
                + "    static boolean isValidPair(String a, String b) { return false; }\n"
                + "    public static String mask(String v) { return v; }\n"
                + "    static boolean isFresh(long a, long b) { return false; }\n"
                + "    static boolean alreadyPromptedToday(String a, String b) { return false; }\n"
                + "    static String updatedText(String a, String b, String c, String d, boolean e) { return a; }\n"
                + "    static String expiredText(String a) { return a; }\n"
                + "    static String failedSaveText(String a) { return a; }\n"
                + "    static String restoredText(String a) { return a; }\n"
                + "}\n");
        write(J + "util/CredentialCapture.java",
                "import org.json.JSONObject;\n"
                + "public final class CredentialCapture {\n"
                + "    static final java.util.Set<String> TARGET_CLASSES = new java.util.HashSet<>();\n"
                + "    static String pendingDay; static long expiredAtMs; static long lastUpdateMs; static long updateCount;\n"
                + "    void install() { installDeferredClassObserver(null); }\n"
                + "    void installDeferredClassObserver(ClassLoader cl) { if (TARGET_CLASSES.contains(\"x\")) { XposedBridge.hookAllMethods(ClassLoader.class, \"loadClass\", null); } }\n"
                + "    void hook() { shouldInterceptRequest(); \"loadUrl\"; \"CRVRequestProxy\"; \"CRVNetworkProxy\"; \"H5NetworkManager\"; }\n"
                + "    void parse(Object raw) { if (raw instanceof JSONObject) { JSONObject jo = (JSONObject) raw; jo.optString(\"url\"); collectHeaders(jo.opt(\"headers\"), out.headers); } }\n"
                + "    void parseMap(java.util.Map<String,Object> map) { map.get(\"headers\"); }\n"
                + "    void collectHeaders(Object o) {}\n"
                + "    void onRequest(String url, java.util.Map<String,String> headers) {\n"
                + "        if (CredentialPolicy.isHostMatch(url, \"h\")) {\n"
                + "            String v = CredentialPolicy.header(headers, \"csr-token\");\n"
                + "            if (CredentialPolicy.isValidValue(\"csr-token\", v) && CredentialPolicy.isValidPair(v, \"u\")) {\n"
                + "                boolean saved = WriteResultPolicy.isSaved(Boolean.TRUE.equals(TokenConfig.save()));\n"
                + "                if (!saved) { Log.err(TAG, CredentialPolicy.failedSaveText(\"3小时公益\")); return; }\n"
                + "                pendingDay.remove(target.id); expiredAtMs = 0L;\n"
                + "                lastUpdateMs = System.currentTimeMillis(); updateCount++;\n"
                + "                Log.record(CredentialPolicy.updatedText(\"3小时公益\", \"CRVRequestProxy\", v, \"u\", true));\n"
                + "                Log.record(CredentialPolicy.restoredText(\"3小时公益\"));\n"
                + "            }\n"
                + "        }\n"
                + "    }\n"
                + "    void markExpired() { Log.record(CredentialPolicy.expiredText(\"3小时公益\")); }\n"
                + "}\n");
        write(J + "util/Log.java", "class Log { void capture(String s) { CapturePolicy.enabled(true, false, false); } }\n");
        write(J + "hook/ApplicationHook.java", "class ApplicationHook { boolean f() { return CapturePolicy.enabled(true, false, false); } }\n");

        List<CredentialHardeningAudit.Check> checks = CredentialHardeningAudit.run(tmp.getRoot().getAbsolutePath());
        assertEquals(12, checks.size());
        for (CredentialHardeningAudit.Check check : checks) {
            assertTrue("应通过：" + check.name, check.pass);
        }
    }

    @Test
    public void baselineFailsAllChecks() throws Exception {
        write(J + "util/CredentialCapture.java",
                "public final class CredentialCapture {\n"
                + "    void onRequest(String url, java.util.Map<String,String> headers) { if (url.contains(target.host)) {} }\n"
                + "}\n");
        write(J + "util/Log.java", "class Log {}\n");
        write(J + "hook/ApplicationHook.java", "class ApplicationHook {}\n");

        List<CredentialHardeningAudit.Check> checks = CredentialHardeningAudit.run(tmp.getRoot().getAbsolutePath());
        assertEquals(12, checks.size());
        for (CredentialHardeningAudit.Check check : checks) {
            assertTrue("基线不应通过：" + check.name, !check.pass);
        }
    }
}
