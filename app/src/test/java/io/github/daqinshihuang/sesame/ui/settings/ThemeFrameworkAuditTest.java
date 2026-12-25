package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class ThemeFrameworkAuditTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static final String J = "app/src/main/java/io/github/daqinshihuang/sesame/";

    private void write(String relative, String content) throws Exception {
        File file = new File(tmp.getRoot(), relative);
        file.getParentFile().mkdirs();
        Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    public void emptyBaselineFailsAllChecks() {
        List<ThemeFrameworkAudit.Check> checks =
                ThemeFrameworkAudit.run(tmp.getRoot().getAbsolutePath());
        int passed = 0;
        for (ThemeFrameworkAudit.Check c : checks) {
            if (c.pass) passed++;
        }
        assertEquals(0, passed);
        assertEquals(13, checks.size());
    }

    @Test
    public void patchedTreePassesAllChecks() throws Exception {
        write(J + "ui/settings/ThemeFrameworkPolicy.java",
                "public final class ThemeFrameworkPolicy {\n"
                        + "    public static final int MAX_DISPLAY_NAME_LENGTH = 16;\n"
                        + "    public static String displayName(String raw) { return \"未命名主题\"; }\n"
                        + "    // Character.isISOControl(c)\n"
                        + "    // 已回退到默认主题\n"
                        + "}\n");

        write(J + "ui/theme/ThemePrefs.kt",
                "fun setThemeId(context: Context, prefId: String): Boolean {\n"
                        + "    val previousId = themeId\n"
                        + "    val previousTheme = activeTheme\n"
                        + "    var resolved = resolve(prefId)\n"
                        + "    refreshInstalledInternal(app)\n"
                        + "    val signature = themeSignature()\n"
                        + "    if (prefsCache.shouldReload(signature)) {\n"
                        + "        SettingMetrics.onThemeReloadSkipped()\n"
                        + "    }\n"
                        + "    themeId = previousId\n"
                        + "    activeTheme = previousTheme\n"
                        + "    runCatching { applyActive(app, previousTheme) }\n"
                        + "    Log.err(\"ThemePrefs\", \"切换主题失败：x\")\n"
                        + "    return true\n"
                        + "}\n"
                        + "/** 经典布局页面跟随主题时的文字/强调色 */\n"
                        + "private fun applyBindingsToApp(context: Context) {\n"
                        + "    fun applySafely(binding: String, action: () -> Unit) {\n"
                        + "        Log.err(\"ThemePrefs\", \"应用主题绑定失败\")\n"
                        + "    }\n"
                        + "    applySafely(BINDING_FLOATING_NAV) {}\n"
                        + "    applySafely(BINDING_MONET) {}\n"
                        + "    applySafely(BINDING_GLASS_LEVEL) {}\n"
                        + "    applySafely(BINDING_GLASS_REFRACTION) {}\n"
                        + "}\n"
                        + "private fun migrateThemeConfigVersion(sp: SharedPreferences) {\n"
                        + "}\n"
                        + "fun onThemeDeleted(context: Context, prefId: String) {\n"
                        + "    removeThemeSettingsKeys(app, prefId)\n"
                        + "    refreshInstalledInternal(app)\n"
                        + "    resolve(themeId)\n"
                        + "}\n"
                        + "private fun removeThemeSettingsKeys(app: Context, prefId: String) {\n"
                        + "}\n");

        write(J + "ui/theme/ThemeStore.kt",
                "object ThemeStore {\n"
                        + "    private val storeLock = Any()\n"
                        + "    fun commitImport(context: Context, prepared: PreparedThemeImport): ThemePackage = synchronized(storeLock) {\n"
                        + "        themeCache.remove(finalDir.absolutePath)\n"
                        + "        return pkg\n"
                        + "    }\n"
                        + "    fun deleteInstalled(context: Context, id: String): Boolean = synchronized(storeLock) {\n"
                        + "        dir.deleteRecursively()\n"
                        + "        themeCache.remove(dir.absolutePath)\n"
                        + "        !dir.exists()\n"
                        + "    }\n"
                        + "    private fun parseThemeDir(dir: File, appVersion: String): ThemePackage? { null }\n"
                        + "}\n");

        write(J + "ui/miuix/MiuixThemeActivity.kt",
                "import kotlinx.coroutines.NonCancellable\n"
                        + "fun ThemeScreen(activity: MiuixThemeActivity) {\n"
                        + "    DisposableEffect(Unit) {\n"
                        + "        onDispose { pendingImport?.let { ThemeStore.discardImport(it) } }\n"
                        + "    }\n"
                        + "    fun select(prefId: String) {\n"
                        + "        if (!ThemeFrameworkPolicy.canStartAction(busy, pendingImport != null)) return\n"
                        + "        if (ThemePrefs.setThemeId(context, prefId)) {\n"
                        + "            ToastUtil.show(context, ThemeFrameworkPolicy.switchSuccessText())\n"
                        + "        } else {\n"
                        + "            ToastUtil.show(context, ThemeFrameworkPolicy.switchFailedText(targetName))\n"
                        + "        }\n"
                        + "    }\n"
                        + "    fun commitPrepared(prepared: PreparedThemeImport) {\n"
                        + "        if (busy) {\n"
                        + "            ThemeStore.discardImport(prepared)\n"
                        + "            return\n"
                        + "        }\n"
                        + "        scope.launch {\n"
                        + "            withContext(NonCancellable) {\n"
                        + "                runCatching { }\n"
                        + "                ThemeFrameworkPolicy.importFailedFallbackText()\n"
                        + "            }\n"
                        + "        }\n"
                        + "    }\n"
                        + "    fun deleteTheme(pkg: ThemePackage) {\n"
                        + "        val wasActive = ThemePrefs.themeId == pkg.prefId\n"
                        + "        scope.launch {\n"
                        + "            withContext(NonCancellable) {\n"
                        + "                ThemePrefs.onThemeDeleted(context, pkg.prefId)\n"
                        + "                ThemeFrameworkPolicy.deleteDoneText(pkg.name, wasActive)\n"
                        + "                ThemeFrameworkPolicy.deleteFailedText()\n"
                        + "            }\n"
                        + "        }\n"
                        + "    }\n"
                        + "    fun misc() {\n"
                        + "        if (!ThemeFrameworkPolicy.canStartAction(busy, pendingImport != null)) return\n"
                        + "        if (!ThemeFrameworkPolicy.canStartAction(busy, pendingImport != null)) return\n"
                        + "        ToastUtil.show(context, ThemeFrameworkPolicy.busyText())\n"
                        + "        ToastUtil.show(context, ThemeFrameworkPolicy.openOnlineFailedText())\n"
                        + "    }\n"
                        + "}\n");

        write(J + "ui/miuix/MiuixThemeOnlineActivity.kt",
                "import kotlinx.coroutines.NonCancellable\n"
                        + "fun OnlineThemeDetailPage() {\n"
                        + "    DisposableEffect(entry.fileUrl) {\n"
                        + "        onDispose {\n"
                        + "            pendingImport?.let { ThemeStore.discardImport(it) }\n"
                        + "        }\n"
                        + "    }\n"
                        + "    scope.launch {\n"
                        + "        withContext(NonCancellable) {\n"
                        + "            withContext(Dispatchers.IO + NonCancellable) { }\n"
                        + "        }\n"
                        + "    }\n"
                        + "}\n");

        List<ThemeFrameworkAudit.Check> checks =
                ThemeFrameworkAudit.run(tmp.getRoot().getAbsolutePath());
        int passed = 0;
        for (ThemeFrameworkAudit.Check c : checks) {
            if (c.pass) passed++;
            else System.out.println("FAIL " + c.name + " | " + c.detail);
        }
        assertEquals(13, passed);
    }
}
