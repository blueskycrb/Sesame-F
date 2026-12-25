package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 主题包导入临时目录清理策略。
 * <p>导入过程会在 app_themes/ 下创建 .tmp-&lt;uuid&gt; / .old-&lt;uuid&gt; 目录；
 * 进程被杀、导入异常中止时这些目录会永久残留，占用体积（每个可达 30MB）。
 * 清理时必须跳过仍在使用的目录（导入确认弹窗可能停留很久），并设一个年龄下限，
 * 避免误删正在进行中的导入。
 */
public final class ThemeTempPolicy {

    public static final String TMP_PREFIX = ".tmp-";
    public static final String OLD_PREFIX = ".old-";
    /** 超过 1 小时未更新的临时目录视为残留 */
    public static final long MAX_AGE_MS = 60L * 60L * 1000L;

    private ThemeTempPolicy() {
    }

    public static boolean isTempDir(String name) {
        return name != null && (name.startsWith(TMP_PREFIX) || name.startsWith(OLD_PREFIX));
    }

    public static boolean shouldDelete(
            String name,
            long lastModifiedMs,
            long nowMs,
            long maxAgeMs,
            boolean inUse
    ) {
        if (inUse || !isTempDir(name)) return false;
        return nowMs - lastModifiedMs >= maxAgeMs;
    }

    public static boolean shouldDelete(String name, long lastModifiedMs, long nowMs, boolean inUse) {
        return shouldDelete(name, lastModifiedMs, nowMs, MAX_AGE_MS, inUse);
    }

    /** 供日志/指标使用；无清理时返回 null */
    public static String describe(int deletedCount) {
        return deletedCount > 0 ? "已清理 " + deletedCount + " 个残留主题临时目录" : null;
    }
}
