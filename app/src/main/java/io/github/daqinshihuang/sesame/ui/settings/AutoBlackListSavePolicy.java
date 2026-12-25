package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 自动拉黑词典（{@code AutoBlackListMap}）写盘结果的判定与失败文案。
 *
 * <p>观察命中计数、过期解禁结果、常规拉黑与永久拉黑四处调用都把 {@code save()} 的
 * {@code boolean} 当语句丢弃：写盘失败时这些记录不会落盘，进程重启后自动拉黑策略
 * 会静默失效且没有任何排查线索。这里只做结果判定与统一文案。
 */
public final class AutoBlackListSavePolicy {

    private AutoBlackListSavePolicy() {
    }

    /** 词典是否真的写进了磁盘 */
    public static boolean isSaved(boolean result) {
        return result;
    }

    /** 观察命中次数累加（尚未拉黑）时写盘失败 */
    public static String confirmHitSaveFailedText() {
        return "自动拉黑：可疑命中次数未能写入词典，重启后计数会丢失";
    }

    /** 过期解禁清扫后写盘失败 */
    public static String sweepExpiredSaveFailedText() {
        return "自动拉黑：清理过期记录后未能写入词典，解禁结果重启后会回滚";
    }

    /** 常规拉黑记录写盘失败 */
    public static String autoBlackSaveFailedText() {
        return "自动拉黑：拉黑记录未能写入词典，重启后该任务会再次尝试";
    }

    /** 交易/支付类永久拉黑记录写盘失败 */
    public static String permanentSaveFailedText() {
        return "自动拉黑：永久拉黑记录未能写入词典，重启后会重新判定";
    }
}
