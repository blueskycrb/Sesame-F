package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 宿主侧 {@code ConfigV2.save()} 结果的判定与失败留痕文案策略。
 *
 * <p>宿主 hook、任务模型与统计工具里有多处把 {@code ConfigV2.save(...)} 当语句裸调，
 * 丢弃布尔返回值：写盘失败时要么毫无提示，要么照样打印「保存完成 / 已自动打开」等成功日志，
 * 掩盖了配置未落盘的问题（进程重启后改动丢失，且用户无从排查）。
 *
 * <p>约定：用 {@link #isSaved(Boolean)} 判定结果；只有保存成功才记录原有成功日志，
 * 失败时按各场景调用对应的失败文案方法留痕，下一步流程不因写盘失败而中断。
 */
public final class ConfigSaveResultPolicy {

    private ConfigSaveResultPolicy() {
    }

    /** {@code ConfigV2.save()} 返回 {@link Boolean}，可能为空；仅 {@code TRUE} 视为落盘成功。 */
    public static boolean isSaved(Boolean result) {
        return Boolean.TRUE.equals(result);
    }

    /** 切号前保存配置失败的留痕文案。 */
    public static String switchSaveFailedText() {
        return "切号前保存配置失败，请检查存储空间";
    }

    /** 好友清理自动切回预演后，配置保存失败的留痕文案。 */
    public static String friendCleanupSaveFailedText() {
        return "好友清理：仅预演开关已自动打开，但配置保存失败，请检查存储空间";
    }

    /** 被水统计配置保存失败的留痕文案。 */
    public static String wateredListSaveFailedText() {
        return "填入被水🍯配置保存失败，请检查存储空间";
    }

    /** 自动黑名单过期清理结果保存失败的留痕文案。 */
    public static String expiredBlacklistSaveFailedText() {
        return "自动黑名单过期清理结果保存失败，请检查存储空间";
    }

    /** 预置黑名单释放结果保存失败的留痕文案。 */
    public static String releasedDefaultsSaveFailedText() {
        return "预置黑名单释放结果保存失败，请检查存储空间";
    }
}
