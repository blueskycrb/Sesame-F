package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 日志页（Miuix 版 {@code MiuixLogViewerActivity} 与原生版 {@code LogScreen}）的操作判定与文案。
 *
 * <p>两套界面各写了一份导出/清空/排序逻辑：导出与清空原本在主线程读文件，
 * 标签拖动结束时无条件 {@code AppConfig.save()}（轻触也算），写盘失败的返回值被丢弃。
 * 这里把「是否真的需要写盘」与提示文案收成一处，两个页面共用，避免文案与判定再次分叉。
 */
public final class LogActionPolicy {

    private LogActionPolicy() {
    }

    /** 只有真的拖动换过位置才写盘：轻触标签不应触发一次整份 AppConfig 写盘。 */
    public static boolean shouldSaveOrder(boolean orderDirty) {
        return orderDirty;
    }

    public static String exportEmptyText() {
        return "暂无可导出的日志";
    }

    /** 单个文件给出路径便于用户直接找到；多个文件只报数量。 */
    public static String exportedText(int count, String firstPath) {
        if (count <= 1) {
            return "已导出: " + (firstPath == null ? "" : firstPath);
        }
        return "已导出 " + count + " 个文件";
    }

    public static String exportFailedText() {
        return "导出失败";
    }

    public static String clearDoneText() {
        return "已清空";
    }

    /** 部分文件删不掉时不能只说「已清空」：宿主正本还在，下一轮增量还会补回来。 */
    public static String clearFailedText() {
        return "清空失败，部分日志文件无法删除";
    }

    /** 写盘失败提示里的主语。 */
    public static String orderSaveItem() {
        return "标签顺序";
    }
}
