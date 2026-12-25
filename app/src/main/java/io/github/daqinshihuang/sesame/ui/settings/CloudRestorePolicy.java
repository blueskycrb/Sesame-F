package io.github.daqinshihuang.sesame.ui.settings;

import java.util.List;

/**
 * 云备份还原的结果判定与提示文案。
 *
 * <p>还原时每个分类（全局配置、账号配置、黑名单、WebDAV 设置、能量统计、趋势历史）
 * 都可能「条目在备份包里存在但写盘失败」。基线只统计成功项，失败项既不进汇总也不提示，
 * 其余分类成功就照常报「还原完成」，界面还会自动返回。这里把成功 / 部分成功 / 全失败
 * 三种结果的消息与判定收成纯函数，避免各处手工拼字符串。
 */
public final class CloudRestorePolicy {

    /** 备份成功但「上次备份」记录没写进磁盘时的后缀 */
    static final String RECORD_FAILED_SUFFIX = "（本次结果未能写入备份记录）";
    /** 还原包写到缓存目录失败（多半是空间不足） */
    static final String TEMP_WRITE_FAILED = "无法写入临时文件，请检查存储空间";
    /** 所选分类在备份包里一个都对不上 */
    static final String NOTHING_RESTORED = "所选内容在备份包中不存在或还原失败";

    private CloudRestorePolicy() {
    }

    /** 临时还原包写盘失败 */
    public static String tempWriteFailedText() {
        return TEMP_WRITE_FAILED;
    }

    /** 备份结果消息：记录写盘失败时如实补一句，避免「一切正常」的假象 */
    public static String recordText(boolean recorded, String message) {
        String base = message == null ? "" : message;
        return recorded ? base : base + RECORD_FAILED_SUFFIX;
    }

    /** 至少有一个分类真的写进了磁盘 */
    public static boolean restoreSucceeded(List<String> done, List<String> failed) {
        return done != null && !done.isEmpty();
    }

    /** 部分成功：有写成功的分类，也有条目存在却写失败的分类 */
    public static boolean isPartial(List<String> done, List<String> failed) {
        return done != null && !done.isEmpty() && failed != null && !failed.isEmpty();
    }

    /**
     * 还原结果消息。
     * <p>全成功「还原完成：A、B」；全失败「还原失败，以下内容未能写入：A」；
     * 部分成功「部分还原完成：A；未能写入：B」；都没对上沿用原有的「不存在或还原失败」。
     */
    public static String restoreMessage(List<String> done, List<String> failed) {
        String okText = join(done);
        String failText = join(failed);
        if (okText.isEmpty() && failText.isEmpty()) {
            return NOTHING_RESTORED;
        }
        if (okText.isEmpty()) {
            return "还原失败，以下内容未能写入：" + failText;
        }
        if (failText.isEmpty()) {
            return "还原完成：" + okText;
        }
        return "部分还原完成：" + okText + "；未能写入：" + failText;
    }

    private static String join(List<String> items) {
        if (items == null || items.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (String item : items) {
            if (item == null || item.trim().isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append('、');
            }
            sb.append(item.trim());
        }
        return sb.toString();
    }
}
