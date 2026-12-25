package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class SystemSettingsAuditTest {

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
        List<SystemSettingsAudit.Check> checks =
                SystemSettingsAudit.run(tmp.getRoot().getAbsolutePath());
        int passed = 0;
        for (SystemSettingsAudit.Check c : checks) {
            if (c.pass) passed++;
        }
        assertEquals(0, passed);
        assertEquals(12, checks.size());
    }

    @Test
    public void patchedTreePassesAllChecks() throws Exception {
        write(J + "ui/settings/SystemSettingsPolicy.java",
                "public final class SystemSettingsPolicy {\n"
                        + "    public static final int DEFAULT_LOG_KEEP_DAYS = 3;\n"
                        + "    public static final int DEFAULT_LOG_MAX_ENTRIES = 500;\n"
                        + "    public static final int DEFAULT_RESET_DAYS = 1;\n"
                        + "    public static boolean isValidPackage(String pkg) { return true; }\n"
                        + "    public static boolean filePermissionGranted(Boolean checked) { return checked != null && checked; }\n"
                        + "    public static int clampKeepDays(int days) { return days; }\n"
                        + "    public static int clampMaxEntries(int entries) { return entries; }\n"
                        + "    public static boolean shouldPersist(int previous, int value) { return previous != value; }\n"
                        + "    public static String notificationInvalidText() { return \"\"; }\n"
                        + "    public static String notificationOpenFailedText() { return \"\"; }\n"
                        + "    public static String batteryRequestFailedText() { return \"\"; }\n"
                        + "    public static String uiModeSaveFailedText() { return \"\"; }\n"
                        + "    public static String updateChannelSwitchedText(String s) { return \"\"; }\n"
                        + "    public static String clipboardUnavailableText(String s) { return \"\"; }\n"
                        + "}\n");

        String main = "fun openNotificationSettings(targetPackage: String): Boolean {\n"
                + "  if (!SystemSettingsPolicy.isValidPackage(targetPackage)) {\n"
                + "    ToastUtil.show(this, SystemSettingsPolicy.notificationInvalidText())\n"
                + "    return false\n"
                + "  }\n"
                + "  ToastUtil.show(this, SystemSettingsPolicy.notificationOpenFailedText())\n"
                + "}\n"
                + "fun isIconHidden(): Boolean {\n"
                + "  return packageManager.getComponentEnabledSetting(alias) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED\n"
                + "}\n"
                + "val hasFilePerm = remember(activity.permissionRefreshKey) {\n"
                + "  SystemSettingsPolicy.filePermissionGranted(PermissionUtil.checkFilePermissions(context))\n"
                + "  SystemSettingsPolicy.filePermissionGranted(null)\n"
                + "  if (PermissionUtil.checkOrRequestFilePermissions(activity)) { activity.permissionRefreshKey++ }\n"
                + "}\n"
                + "if (saveAppConfigOrToast(context)) { } else {\n"
                + "  AppConfig.INSTANCE.logViewByRun = !it\n"
                + "  AppConfig.INSTANCE.keepWifiOnWake = !it\n"
                + "  AppConfig.INSTANCE.batteryPerm = !it\n"
                + "  AppConfig.INSTANCE.wakeScreenOnNetworkFail = !it\n"
                + "}\n"
                + "val saved = saveUiMode(context, darkMode = it, followSystem = false)\n"
                + "ToastUtil.show(context, SystemSettingsPolicy.uiModeSaveFailedText())\n"
                + "ToastUtil.show(context, SystemSettingsPolicy.uiModeSaveFailedText())\n"
                + "if (SettingsFunctionPolicy.isActivityAlive(activity.isFinishing, activity.isDestroyed)) { }\n"
                + "val targetPackage = \"com.eg.android.AlipayGphone\"\n"
                + "if (!SystemSettingsPolicy.isValidPackage(targetPackage)) {\n"
                + "  ToastUtil.show(context, SystemSettingsPolicy.batteryRequestFailedText())\n"
                + "}\n"
                + "val value = SystemSettingsPolicy.clampKeepDays(keepDays.roundToInt())\n"
                + "val entries = SystemSettingsPolicy.clampMaxEntries(maxEntries.roundToInt())\n"
                + "if (SystemSettingsPolicy.shouldPersist(previous, value)) {\n"
                + "  AppConfig.INSTANCE.logKeepDays = previous ?: SystemSettingsPolicy.DEFAULT_LOG_KEEP_DAYS\n"
                + "}\n"
                + "val previousNext = AppConfig.INSTANCE.blacklistResetNextAt ?: 0L\n"
                + "AppConfig.INSTANCE.blacklistResetNextAt = previousNext\n"
                + "SettingsFunctionPolicy.safeStart(Runnable { context.startActivity(Intent(context, MiuixThemeActivity::class.java)) })\n"
                + "SettingsFunctionPolicy.safeStart(Runnable { context.startActivity(Intent(context, MiuixAboutActivity::class.java)) })\n"
                + "SettingsFunctionPolicy.safeStart(Runnable { })\n";
        write(J + "ui/miuix/MiuixMainActivity.kt", main);

        String nativeScreen = "val openThemes = {\n"
                + "  SettingsFunctionPolicy.safeStart(Runnable { context.startActivity(Intent(context, MiuixThemeActivity::class.java)) })\n"
                + "}\n"
                + "SettingsFunctionPolicy.safeStart(Runnable { context.startActivity(Intent(context, MiuixAboutActivity::class.java)) })\n"
                + "SystemSettingsPolicy.filePermissionGranted(PermissionUtil.checkFilePermissions(context))\n"
                + "SystemSettingsPolicy.filePermissionGranted(null)\n"
                + "if (PermissionUtil.checkOrRequestFilePermissions(activity)) { activity.permissionRefreshKey++ }\n"
                + "AppConfig.INSTANCE.logViewByRun = !it\n"
                + "AppConfig.INSTANCE.keepWifiOnWake = !it\n"
                + "AppConfig.INSTANCE.batteryPerm = !it\n"
                + "AppConfig.INSTANCE.wakeScreenOnNetworkFail = !it\n"
                + "val saved = saveUiMode(activity, darkMode = it, followSystem = false)\n"
                + "SystemSettingsPolicy.uiModeSaveFailedText()\n"
                + "SystemSettingsPolicy.uiModeSaveFailedText()\n"
                + "SettingsFunctionPolicy.isActivityAlive(activity.isFinishing, activity.isDestroyed)\n"
                + "SystemSettingsPolicy.isValidPackage(targetPackage)\n"
                + "SystemSettingsPolicy.batteryRequestFailedText()\n"
                + "SystemSettingsPolicy.clampKeepDays(keepDays.roundToInt())\n"
                + "SystemSettingsPolicy.clampMaxEntries(maxEntries.roundToInt())\n"
                + "SystemSettingsPolicy.shouldPersist(previous, value)\n"
                + "SettingsFunctionPolicy.clampDays(AppConfig.INSTANCE.blacklistResetDays ?: 1)\n"
                + "val previousNext = AppConfig.INSTANCE.blacklistResetNextAt ?: 0L\n"
                + "AppConfig.INSTANCE.blacklistResetNextAt = previousNext\n";
        write(J + "ui/theme/layouts/NativeThemeScreen.kt", nativeScreen);

        String about = "onClick = {\n"
                + "  val started = SettingsFunctionPolicy.safeStart(Runnable {\n"
                + "    activity.startActivity(Intent(activity, MiuixUserGuideActivity::class.java))\n"
                + "  })\n"
                + "}\n"
                + "ToastUtil.show(activity, SystemSettingsPolicy.updateChannelSwitchedText(channelName))\n"
                + "val copied = try {\n"
                + "  clipboard?.setPrimaryClip(clip)\n"
                + "  clipboard != null\n"
                + "} catch (e: Exception) { false }\n"
                + "ToastUtil.show(activity, SystemSettingsPolicy.clipboardUnavailableText(QQ_GROUP_NUMBER))\n";
        write(J + "ui/miuix/MiuixAboutActivity.kt", about);

        List<SystemSettingsAudit.Check> checks =
                SystemSettingsAudit.run(tmp.getRoot().getAbsolutePath());
        int passed = 0;
        for (SystemSettingsAudit.Check c : checks) {
            if (c.pass) passed++;
            else System.out.println("FAIL " + c.name + " | " + c.detail);
        }
        assertEquals(12, passed);
    }
}
