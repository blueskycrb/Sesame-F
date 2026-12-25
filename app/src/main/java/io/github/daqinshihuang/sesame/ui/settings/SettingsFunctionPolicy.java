package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 设置 →「功能」分组全项加强的纯 JVM 策略。
 *
 * <p>覆盖好友统计、今日概览、扩展功能、日志开关/留存、云端备份五个入口的统一文案、
 * 延时常量与安全判定：避免页面里继续硬编码提示语与魔法数字，也便于 JUnit 直接回归。
 */
public final class SettingsFunctionPolicy {

    /** 删除好友后等待宿主清理本地统计再重读列表的延时（毫秒）。 */
    public static final long FRIEND_DELETE_REFRESH_DELAY_MS = 2500L;

    /** 黑名单重置周期的最小/最大天数，与 LogRetentionSettings 滑块范围一致。 */
    public static final int MIN_RESET_DAYS = 1;
    public static final int MAX_RESET_DAYS = 30;

    private SettingsFunctionPolicy() {
    }

    // ── 好友统计 ────────────────────────────────────────────────────────

    public static String normalizeQuery(String query) {
        if (query == null) return "";
        return query.trim();
    }

    public static String clipboardCopiedText() {
        return "已复制好友ID";
    }

    public static String clipboardCopyFailedText() {
        return "复制失败，请检查剪贴板权限";
    }

    public static String friendDeleteSentText(String name) {
        String safe = (name == null || name.trim().isEmpty()) ? "该好友" : name.trim();
        return "已提交删除「" + safe + "」，稍后刷新列表";
    }

    public static String friendDeleteFailedText() {
        return "删除请求未送达宿主，请确认支付宝正在运行";
    }

    public static String friendListReloadFailedText() {
        return "列表刷新失败，请重新进入好友统计";
    }

    // ── 今日概览 ────────────────────────────────────────────────────────

    /** 接口冷却剩余时间文案：不足 1 分钟不写成「还剩 1 分钟」，避免误导。 */
    public static String cooldownRemainText(long remainMs) {
        if (remainMs <= 0L) return "即将结束";
        long minutes = remainMs / 60_000L;
        if (minutes < 1L) return "不足 1 分钟";
        return "还剩 " + minutes + " 分钟";
    }

    public static String clearCooldownsConfirmTitle() {
        return "清除接口冷却";
    }

    public static String clearCooldownsConfirmText() {
        return "将清除宿主记录的全部接口冷却并重新拉取快照。\n"
                + "清除后可能立即再次触发限流，确认继续？";
    }

    public static String clearCooldownsConfirmAction() {
        return "清除并刷新";
    }

    // ── 扩展功能 ────────────────────────────────────────────────────────

    public static String extensionQuerySentText() {
        return "已发送查询请求，请在森林日志查看结果！";
    }

    public static String extensionSendFailedText() {
        return "请求未送达宿主，请确认支付宝正在运行";
    }

    public static String dishCountLoadingText() {
        return "正在统计光盘行动图片…";
    }

    public static String dishCountText(Integer count) {
        if (count == null) return dishCountLoadingText();
        int n = count < 0 ? 0 : count;
        if (n == 0) return "当前没有光盘行动图片，无需清空。";
        return "确认清空 " + n + " 组光盘行动图片？";
    }

    public static String dishClearSuccessText() {
        return "光盘行动图片清空成功";
    }

    public static String dishClearFailedText() {
        return "光盘行动图片清空失败";
    }

    // ── 日志开关 / 留存 ─────────────────────────────────────────────────

    public static String logClearFailedText(String name) {
        String safe = (name == null || name.trim().isEmpty()) ? "该类" : name.trim();
        return "「" + safe + "」日志清理失败，请检查存储权限";
    }

    public static int clampDays(int days) {
        if (days < MIN_RESET_DAYS) return MIN_RESET_DAYS;
        if (days > MAX_RESET_DAYS) return MAX_RESET_DAYS;
        return days;
    }

    public static boolean isDaysWithinRange(int days) {
        return days >= MIN_RESET_DAYS && days <= MAX_RESET_DAYS;
    }

    // ── 通用 ────────────────────────────────────────────────────────────

    public static String activityStartFailedText() {
        return "打开页面失败，请稍后重试";
    }

    public static String accountsLoadFailedText() {
        return "账号列表加载失败，请重新进入";
    }

    /** 安全执行页面跳转动作：捕获启动异常，避免二次页崩溃连带设置页退出。 */
    public static boolean safeStart(Runnable action) {
        if (action == null) return false;
        try {
            action.run();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Compose 后台回调的页面存活守卫：Activity 正在结束或已销毁时不再改写状态。 */
    public static boolean isActivityAlive(boolean finishing, boolean destroyed) {
        return !finishing && !destroyed;
    }
}
