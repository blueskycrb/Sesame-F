package io.github.daqinshihuang.sesame.data;

import io.github.daqinshihuang.sesame.data.task.ConcurrencyGate;

/**
 * 执行强度与并发线程的「现场记录 + 归因提示」。
 *
 * <p>用途有两个：
 * <ul>
 *   <li>每轮开始把当前的强度与线程数写进运行日志，出问题时能对上当时的设置；</li>
 *   <li>异常/崩溃时若非默认口径，追加一句归因提示，避免把「自己开太猛」误报成程序缺陷。</li>
 * </ul>
 *
 * <p>默认口径（稳字当头 + 线程 2）下 {@link #blameHint()} 返回空串，不打扰正常日志。
 */
public final class StressHint {

    private StressHint() {
    }

    /** 当前设置的一句话描述，如「执行强度=火力全开｜并发线程=6」。 */
    public static String current() {
        try {
            boolean enabled = PerformanceMode.isEnabled();
            String level = enabled ? PerformanceMode.getLevel().getLabel() : "未启用";
            return "执行强度=" + level + "｜并发线程=" + ConcurrencyGate.limit();
        } catch (Throwable t) {
            return "执行强度=?｜并发线程=?";
        }
    }

    /** 是否偏离默认口径（强度非稳字当头，或线程数大于默认）。 */
    public static boolean isNonDefault() {
        try {
            if (ConcurrencyGate.limit() > ConcurrencyGate.DEFAULT) {
                return true;
            }
            return PerformanceMode.isEnabled() && PerformanceMode.getLevel() != PerformanceMode.Level.STEADY;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 非默认口径时的归因提示；默认口径返回空串。 */
    public static String blameHint() {
        if (!isNonDefault()) {
            return "";
        }
        return "【归因提示】当前" + current() + "，已偏离默认口径；"
                + "若反复异常、卡顿、被杀或崩溃，请先改回「稳字当头 + 线程2」再复现，本行以下的错误不一定来自程序缺陷";
    }
}
