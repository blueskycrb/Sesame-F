package io.github.daqinshihuang.sesame.ui.settings;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 进程死因的纯逻辑：把 {@code ApplicationExitInfo} 的 reason 码翻成一句中文，并拼成日志行。
 *
 * <p>reason 码与 {@code android.app.ApplicationExitInfo} 的常量值一一对应（API 30 才有该类），
 * 这里写成纯数字常量，策略类不依赖 Android 类，便于单测。
 */
public final class ProcessExitPolicy {

    public static final int REASON_UNKNOWN = 0;
    public static final int REASON_EXIT_SELF = 1;
    public static final int REASON_SIGNALED = 2;
    public static final int REASON_LOW_MEMORY = 3;
    public static final int REASON_CRASH = 4;
    public static final int REASON_CRASH_NATIVE = 5;
    public static final int REASON_ANR = 6;
    public static final int REASON_INITIALIZATION_FAILURE = 7;
    public static final int REASON_PERMISSION_CHANGE = 8;
    public static final int REASON_EXCESSIVE_RESOURCE_USAGE = 9;
    public static final int REASON_USER_REQUESTED = 10;
    public static final int REASON_USER_STOPPED = 11;
    public static final int REASON_DEPENDENCY_DIED = 12;
    public static final int REASON_OTHER = 13;
    public static final int REASON_FREEZER = 14;
    public static final int REASON_PACKAGE_STATE_CHANGE = 15;
    public static final int REASON_PACKAGE_UPDATED = 16;

    private ProcessExitPolicy() {
    }

    /** reason 码 → 中文说法；未知码按「原因未知#码值」保留，便于以后对照新系统。 */
    public static String reasonText(int reason) {
        switch (reason) {
            case REASON_UNKNOWN:
                return "原因未知";
            case REASON_EXIT_SELF:
                return "进程主动退出";
            case REASON_SIGNALED:
                return "被信号杀死";
            case REASON_LOW_MEMORY:
                return "内存不足被回收";
            case REASON_CRASH:
                return "Java 崩溃";
            case REASON_CRASH_NATIVE:
                return "Native 崩溃";
            case REASON_ANR:
                return "无响应被系统结束";
            case REASON_INITIALIZATION_FAILURE:
                return "初始化失败";
            case REASON_PERMISSION_CHANGE:
                return "权限变更导致退出";
            case REASON_EXCESSIVE_RESOURCE_USAGE:
                return "资源占用过高被结束";
            case REASON_USER_REQUESTED:
                return "用户主动结束";
            case REASON_USER_STOPPED:
                return "用户强制停止";
            case REASON_DEPENDENCY_DIED:
                return "依赖进程退出";
            case REASON_OTHER:
                return "其它原因";
            case REASON_FREEZER:
                return "被系统冻结后回收";
            case REASON_PACKAGE_STATE_CHANGE:
                return "应用状态变更";
            case REASON_PACKAGE_UPDATED:
                return "应用被更新";
            default:
                return "原因未知#" + reason;
        }
    }

    /**
     * 拼成运行日志的一行，例如：
     * {@code 进程死因🪦 11-02 08:13 内存不足被回收（reason=3, importance=100）}。
     * description 为空时省略括号里的描述。
     */
    public static String format(long timestamp, int reason, String description, int importance) {
        StringBuilder line = new StringBuilder("进程死因🪦 ");
        if (timestamp > 0L) {
            line.append(new SimpleDateFormat("MM-dd HH:mm", Locale.ROOT)
                    .format(new Date(timestamp))).append(' ');
        }
        line.append(reasonText(reason));
        line.append("（reason=").append(reason);
        if (description != null && !description.trim().isEmpty()) {
            line.append(", ").append(description.trim());
        }
        if (importance > 0) {
            line.append(", importance=").append(importance);
        }
        return line.append('）').toString();
    }
}
