package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class ThemePackageAuditTest {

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
        List<ThemePackageAudit.Check> checks =
                ThemePackageAudit.run(tmp.getRoot().getAbsolutePath());
        int passed = 0;
        for (ThemePackageAudit.Check c : checks) {
            if (c.pass) passed++;
        }
        assertEquals(0, passed);
        assertEquals(12, checks.size());
    }

    @Test
    public void patchedTreePassesAllChecks() throws Exception {
        write(J + "ui/settings/ThemePackagePolicy.java",
                "public final class ThemePackagePolicy {\n"
                        + "    public static final int MAX_PROPS_DEPTH = 8;\n"
                        + "    public static boolean isValidZipEntryPath(String name) { return true; }\n"
                        + "}\n");

        write(J + "ui/theme/ThemeParser.kt",
                "object ThemeParser {\n"
                        + "    val text = ThemePackagePolicy.cleanText(node.asText())\n"
                        + "    if (minAppVersion != null && !ThemePackagePolicy.isValidVersion(minAppVersion)) {}\n"
                        + "    if (pageId in pages) hideOn.add(pageId)\n"
                        + "    if (!ThemePackagePolicy.isPropsDepthAllowed(depth)) {}\n"
                        + "    if (!ThemePackagePolicy.isPropsKeyAllowed(e.key)) {}\n"
                        + "    if (!ThemePackagePolicy.isPropsStringAllowed(text)) {}\n"
                        + "    if (!ThemePackagePolicy.isPropsArrayAllowed(node.size())) {}\n"
                        + "    if (!ThemePackagePolicy.isPropsCountAllowed(node.size())) {}\n"
                        + "    val bindings = HashSet<String>()\n"
                        + "    if (!bindings.add(binding)) {}\n"
                        + "}\n");

        write(J + "ui/theme/ThemeStore.kt",
                "object ThemeStore {\n"
                        + "    if (!ThemePackagePolicy.isValidZipEntryPath(name)) {}\n"
                        + "    ?.sortedBy { it.name.lowercase(Locale.ROOT) }\n"
                        + "    if (themeCache.size > 48) {}\n"
                        + "    fun exportInstalled(context: Context, id: String, output: OutputStream): Boolean {\n"
                        + "        val json = ThemeParser.toJson(pkg).toByteArray(Charsets.UTF_8)\n"
                        + "        zip.putNextEntry(ZipEntry(name))\n"
                        + "        return true\n"
                        + "    }\n"
                        + "}\n");

        write(J + "ui/miuix/MiuixThemeActivity.kt",
                "fun ThemeScreen() {\n"
                        + "    val exportLauncher = rememberLauncherForActivityResult(\n"
                        + "        ActivityResultContracts.CreateDocument(\"application/zip\")\n"
                        + "    ) { uri -> }\n"
                        + "    ThemeStore.exportInstalled(context, pkg.id, out)\n"
                        + "    ThemePackagePolicy.exportFileName(pkg.id, pkg.version)\n"
                        + "    ThemePackagePolicy.exportDoneText(pkg.name)\n"
                        + "    ThemeActionButton(text = \"导出\", onClick = {\n"
                        + "        if (ThemeFrameworkPolicy.canStartAction(busy, pendingImport != null)) {\n"
                        + "            importLauncher.launch(arrayOf(\"*/*\"))\n"
                        + "        }\n"
                        + "    })\n"
                        + "    ThemePackagePolicy.importFailedText(t.message)\n"
                        + "    ThemePackagePolicy.overwriteDialogText(oldLabel, newLabel, prepared.theme.updateSummary)\n"
                        + "    ThemePackagePolicy.deleteDialogText(pkg.name)\n"
                        + "}\n");

        write(J + "model/task/localTheme/ThemeArchiveInstaller.java",
                "class ThemeArchiveInstaller {\n"
                        + "    if (Character.isISOControl(str.charAt(i))) {\n"
                        + "        throw new IOException(\"invalid archive path\");\n"
                        + "    }\n"
                        + "}\n");

        List<ThemePackageAudit.Check> checks =
                ThemePackageAudit.run(tmp.getRoot().getAbsolutePath());
        int passed = 0;
        for (ThemePackageAudit.Check c : checks) {
            if (c.pass) passed++;
            else System.out.println("FAIL " + c.name + " | " + c.detail);
        }
        assertEquals(12, passed);
    }
}
