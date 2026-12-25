package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 三级页顶栏「执行」按钮的前置决策。
 *
 * <p>基线里点「执行」直接把请求发给宿主，不先保存本页内存改动：用户刚拨完开关就点执行，
 * 宿主读到的仍是磁盘上的旧配置。这里要求有改动时先落盘、落盘失败则取消执行，忙时直接拒绝。
 */
public final class ExecutePrecheckPolicy {

    public enum Decision {
        /** 无改动，直接发送执行请求 */
        EXECUTE,
        /** 有改动，先保存成功再发送执行请求 */
        SAVE_FIRST,
        /** 互斥门被占用（导入/导出/保存进行中），不允许执行 */
        BLOCK_BUSY
    }

    private ExecutePrecheckPolicy() {
    }

    public static Decision decide(boolean hasChanges, boolean busy) {
        if (busy) return Decision.BLOCK_BUSY;
        return hasChanges ? Decision.SAVE_FIRST : Decision.EXECUTE;
    }

    public static String saveBlockedMessage() {
        return "改动保存失败，已取消执行";
    }
}
