package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 导入 / 导出前的数据一致性检查与序号回滚。
 *
 * <p>基线问题：
 * <ul>
 *   <li>导入直接覆盖，不检查页面上是否有未保存的编辑；</li>
 *   <li>导出读的是磁盘文件，刚改的配置不在导出内容里，也不给提示；</li>
 *   <li>导出文件名在 UI 线程计算（UserIdMap 未命中会读 self.json 并做 Jackson 解析）；</li>
 *   <li>用户取消系统文件选择器，当日序号也已经被消耗。</li>
 * </ul>
 */
public final class ImportExportPolicy {

    private ImportExportPolicy() {
    }

    /** 有未保存改动时，导入前先弹出覆盖提示。 */
    public static boolean shouldWarnImport(boolean hasChanges) {
        return hasChanges;
    }

    public static String importWarnText() {
        return "当前有未保存的改动，导入会用所选文件覆盖本账号配置（旧配置仍会保留备份）。继续导入？";
    }

    /** 导出前若还有未保存改动，先落盘再导出，否则导出的是旧配置。 */
    public static boolean shouldSaveBeforeExport(boolean hasChanges) {
        return hasChanges;
    }

    /** 用户取消系统选择器（picked=false）时要归还刚预占的序号。 */
    public static boolean shouldRollbackSequence(boolean picked) {
        return !picked;
    }

    public static int rollbackSequence(int current) {
        return current <= 0 ? 0 : current - 1;
    }
}
