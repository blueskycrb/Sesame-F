package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class SettingsFunctionAuditTest {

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
        List<SettingsFunctionAudit.Check> checks =
                SettingsFunctionAudit.run(tmp.getRoot().getAbsolutePath());
        int passed = 0;
        for (SettingsFunctionAudit.Check c : checks) {
            if (c.pass) passed++;
        }
        assertEquals(0, passed);
        assertEquals(12, checks.size());
    }

    @Test
    public void patchedTreePassesAllChecks() throws Exception {
        write(J + "ui/settings/SettingsFunctionPolicy.java",
                "public final class SettingsFunctionPolicy {\n"
                + "    public static final long FRIEND_DELETE_REFRESH_DELAY_MS = 2500L;\n"
                + "    public static String cooldownRemainText(long remainMs) { return \"\"; }\n"
                + "    public static int clampDays(int days) { return days; }\n"
                + "    public static boolean safeStart(Runnable action) { return true; }\n"
                + "    public static boolean isActivityAlive(boolean finishing, boolean destroyed) { return true; }\n"
                + "}\n");

        String deleteBody = ".setPositiveButton(\"删除\") { _, _ ->\n"
                + "  val sent = HostBridge.send(activity, \"deleteFriend\", target.id, null, false)\n"
                + "  SettingsFunctionPolicy.friendDeleteSentText(target.name)\n"
                + "  SettingsFunctionPolicy.friendDeleteFailedText()\n"
                + "  if (sent) {\n"
                + "    kotlinx.coroutines.delay(SettingsFunctionPolicy.FRIEND_DELETE_REFRESH_DELAY_MS)\n"
                + "    if (!SettingsFunctionPolicy.isActivityAlive(activity.isFinishing, activity.isDestroyed)) return@launch\n"
                + "    val reloaded = withContext(Dispatchers.IO) {\n"
                + "      FriendWatch.getList()\n"
                + "    }\n"
                + "    SettingsFunctionPolicy.friendListReloadFailedText()\n"
                + "  }\n"
                + "}\n"
                + ".setNegativeButton(\"取消\") { _, _ -> deleteTarget = null }";
        String friend = "menuTarget?.let { target ->\n"
                + "  DisposableEffect(dialog) { onDispose {} }\n"
                + "  SettingsFunctionPolicy.clipboardCopyFailedText()\n"
                + "}\n"
                + "// 删除好友要二次确认\n"
                + deleteBody
                + "DisposableEffect(dialog) { onDispose {} }\n"
                + "SettingsFunctionPolicy.normalizeQuery(query)\n";
        write(J + "ui/miuix/MiuixFriendStatsActivity.kt", friend);

        String today = "var showClearConfirm by remember { mutableStateOf(false) }\n"
                + "ConfirmDialog(\n"
                + "  title = SettingsFunctionPolicy.clearCooldownsConfirmTitle()\n"
                + ")\n"
                + "Scaffold(\n"
                + "IconButton(onClick = { showClearConfirm = true }, enabled = !loading && !clearing) {\n"
                + "  contentDescription = TodayStatusPolicy.refreshDescription(loading || clearing)\n"
                + "}\n"
                + "SettingsFunctionPolicy.cooldownRemainText(cooldown.remainMs)\n"
                + "lower.contains(\"receivefarmaward\") || (lower.contains(\"receive\") && lower.contains(\"award\"))\n";
        write(J + "ui/miuix/MiuixTodayActivity.kt", today);

        String ext = "fun sendItemsBroadcast(type: String, method: String, data: String?): Boolean {\n"
                + "  val sent = when (type) {\n"
                + "    else -> { ToastUtil.show(this, GuideExtensionPolicy.unknownRequestText(type)); return false }\n"
                + "  }\n"
                + "  if (!sent) ToastUtil.show(this, SettingsFunctionPolicy.extensionSendFailedText())\n"
                + "  return sent\n"
                + "}\n"
                + "@Composable\nfun ExtensionsScreen() {\n"
                + "if (activity.sendItemsBroadcast(pair.first, pair.second, null)) {}\n"
                + "if (showDishDialog) {\n"
                + "  withContext(Dispatchers.IO) {\n"
                + "    TokenConfig.getDishImageCount()\n"
                + "  }\n"
                + "  SettingsFunctionPolicy.dishCountText(dishCount)\n"
                + "}\n"
                + "if (showClearQueueDialog) {\n"
                + "  if (dishCount == null || dishCount == -1) return@onConfirm\n"
                + "  TokenConfig.clearDishImage()\n"
                + "  if (sent) ToastUtil.show(context, GuideExtensionPolicy.clearQueueSentText())\n"
                + "  if (sent) {\n"
                + "}\n";
        write(J + "ui/miuix/MiuixExtensionsActivity.kt", ext);

        StringBuilder main = new StringBuilder();
        main.append("private fun rememberLogClearer(): (String) -> Unit {\n")
                .append("  FileUtil.clearLog(name)\n")
                .append("  SettingsFunctionPolicy.logClearFailedText(name)\n")
                .append("}\n")
                .append("SettingsFunctionPolicy.clampDays(AppConfig.INSTANCE.blacklistResetDays ?: 1)\n");
        for (int i = 0; i < 5; i++) {
            main.append("SettingsFunctionPolicy.safeStart(Runnable {})\n")
                    .append("SettingsFunctionPolicy.activityStartFailedText()\n");
        }
        write(J + "ui/miuix/MiuixMainActivity.kt", main.toString());

        String cloud = "fun writeConfig(): Boolean {\n"
                + "  if (!saved) {\n"
                + "    ToastUtil.show(context, CloudBackupPolicy.saveFailedToast())\n"
                + "    return false\n"
                + "  }\n"
                + "}\n"
                + "/** 写盘前校验 */\n"
                + "SettingsFunctionPolicy.accountsLoadFailedText()\n"
                + "SettingsFunctionPolicy.accountsLoadFailedText()\n"
                + "SmallTitle(text = \"操作\")\n"
                + "enabled = !busy && !fullBusy\n"
                + "SmallTitle(text = \"本地整包\")\n"
                + "if (busy || showConfirm) return@onConfirm\n";
        write(J + "ui/miuix/MiuixCloudBackupActivity.kt", cloud);

        List<SettingsFunctionAudit.Check> checks =
                SettingsFunctionAudit.run(tmp.getRoot().getAbsolutePath());
        int passed = 0;
        for (SettingsFunctionAudit.Check c : checks) {
            if (c.pass) passed++;
            else System.out.println("FAIL " + c.name + " | " + c.detail);
        }
        assertEquals(12, passed);
    }
}
