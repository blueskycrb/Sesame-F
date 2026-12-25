package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 业务写盘结果的判定与失败文案。
 *
 * <p>{@code FileUtil.write2File(..)} / {@code write2FileBytes(..)} 的返回值此前被大量调用点
 * 当语句丢弃：写临时文件、重命名替换、权限检查任一步失败都会返回 {@code false}，
 * 但调用方既不记日志也无提示，进程重启后表现为状态快照、统计、好友数据莫名回退。
 * 这里只负责「是否写成功」与统一文案，调用方保持原流程不中断。
 */
public final class WriteResultPolicy {

    private WriteResultPolicy() {
    }

    /** 写盘是否成功 */
    public static boolean isSaved(boolean result) {
        return result;
    }

    /** 统一失败文案：「<场景>写盘失败，重启后可能回退」 */
    public static String failedText(String scene) {
        String name = scene == null || scene.trim().isEmpty() ? "数据" : scene.trim();
        return name + "写盘失败，重启后可能回退";
    }
}
