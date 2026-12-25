package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 删除配置/账号时的统一策略。
 *
 * <p>基线里「删除配置」弹窗只写「确认删除该配置？」（不显示是哪个账号），删除前不备份，
 * 删除后不通知宿主重载、不清掉 AppConfig 里的全局模式标记，也没有恢复入口；
 * 主界面删除账号时也把这些附属记录留了下来（下次登录自动套用旧全局模式、旧切号顺序、旧定时任务）。
 */
public final class ConfigDeletePolicy {

    private ConfigDeletePolicy() {
    }

    /** 删除前必须先留一份可恢复的备份。 */
    public static boolean shouldBackupBeforeDelete() {
        return true;
    }

    /** 弹窗里展示的账号名：优先昵称，其次账号，最后退回 userId/默认。 */
    public static String displayName(String accountName, String userId) {
        String name = accountName == null ? "" : accountName.trim();
        if (!name.isEmpty()) return name;
        if (userId == null || userId.isEmpty()) return "默认";
        return userId;
    }

    public static String confirmText(String displayName) {
        return "确认删除「" + displayName + "」的配置？删除前会自动备份一份，可在「备份恢复」中找回。";
    }

    public static String deletedText(String displayName) {
        return "已删除「" + displayName + "」的配置（已备份）";
    }

    public static String deleteFailedText() {
        return "配置删除失败";
    }

    /** 需要清理 AppConfig 里该账号的全局模式标记（全局页本身与空 uid 不用清）。 */
    public static boolean shouldClearGlobalMode(String userId) {
        return userId != null && !userId.isEmpty() && !"global".equals(userId);
    }

    /** 只有当前加载的配置就是这个账号时才 unload，避免把别的账号一起卸掉。 */
    public static boolean shouldUnload(String currentUserId, String deletedUserId) {
        return deletedUserId != null && deletedUserId.equals(currentUserId);
    }

    /** 删除成功后要通知宿主重载当前账号配置。 */
    public static boolean shouldNotifyHost(boolean deleted) {
        return deleted;
    }
}
