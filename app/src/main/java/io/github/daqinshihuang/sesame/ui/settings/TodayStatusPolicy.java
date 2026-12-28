package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 今日概览页（{@code MiuixTodayActivity}）的状态标题、摘要、空态提示与重试判定策略。
 *
 * <p>基线里失败后「宿主未响应」会一直挂着，即使点右上角刷新也先显示旧错误；
 * 首次拉取失败时没有就地重试入口，状态文案分散在三个 when 分支里硬编码。
 * 这里把只读状态文案与「是否显示重试」收口成纯逻辑，便于单测与复用。
 */
public final class TodayStatusPolicy {

    /** 读取中短提示。 */
    public static final String LOADING_TEXT = "读取中…";
    /** 首次加载失败时的标题。 */
    public static final String HOST_NOT_RESPONDING_TITLE = "宿主未响应";
    /** 无数据标题。 */
    public static final String NO_DATA_TITLE = "暂无数据";
    /** 风控限停标题。 */
    public static final String SUSPENDED_TITLE = "风控限停中";
    /** 宿主离线标题。 */
    public static final String HOST_OFFLINE_TITLE = "宿主离线";
    /** 正常标题。 */
    public static final String NORMAL_TITLE = "正常";
    /** 首次加载失败时的重试按钮文案。 */
    public static final String RETRY_TEXT = "重试";
    /** 刷新按钮的无障碍描述（空闲）。 */
    public static final String REFRESH_DESC = "清除接口冷却并刷新";
    /** 刷新按钮的无障碍描述（进行中）。 */
    public static final String CLEARING_DESC = "清除接口冷却并刷新中";

    /** 快照超过这个时长就算过期：页面只在进入/回前台拉取，长时间停留时必须提示，否则会把旧数字当现状 */
    public static final long STALE_AFTER_MS = 10 * 60 * 1000L;

    private TodayStatusPolicy() {
    }

    /**
     * 快照过期提示。
     *
     * @param generatedAt 快照生成时间（毫秒），0 表示没有有效时间
     * @param now         当前时间（毫秒）
     * @param staleAfterMs 超过多久算过期
     * @return 未过期或时间无效时返回 null
     */
    public static String staleHint(long generatedAt, long now, long staleAfterMs) {
        if (generatedAt <= 0L || now <= 0L) return null;
        long ageMs = now - generatedAt;
        if (ageMs < staleAfterMs) return null;
        long minutes = ageMs / 60_000L;
        if (minutes < 60L) return "快照已 " + minutes + " 分钟未更新，可能不是当前状态";
        return "快照已 " + (minutes / 60L) + " 小时未更新，可能不是当前状态";
    }

    /**
     * 宿主内模块版本与 App 版本不一致时的提示。
     *
     * <p>快照里的版本是宿主进程里那份代码的版本，和 App 自身版本可以不同：
     * 可能是页面停留在旧快照，也可能是内置了旧模块（或同时内置了多个模块抢同一个回环端口）。
     *
     * @return 一致、任一为空时返回 null
     */
    public static String versionMismatchHint(String hostVersion, String appVersion) {
        String host = hostVersion == null ? "" : hostVersion.trim();
        String app = appVersion == null ? "" : appVersion.trim();
        if (host.isEmpty() || app.isEmpty() || host.equals(app)) return null;
        return "宿主内运行的是 v" + host + "，当前 App 是 v" + app
                + "：可能是旧快照，或内置的模块不是这一版";
    }

    /** 顶部状态标题：优先报错误，其次是限停/离线，最后才是正常。 */
    public static String statusTitle(boolean hasReport, boolean suspended, boolean online,
                                     String error, boolean loading) {
        if (!hasReport && error != null) return HOST_NOT_RESPONDING_TITLE;
        if (!hasReport && loading) return LOADING_TEXT;
        if (!hasReport) return NO_DATA_TITLE;
        if (suspended) return SUSPENDED_TITLE;
        if (!online) return HOST_OFFLINE_TITLE;
        return NORMAL_TITLE;
    }

    /**
     * 顶部状态摘要。
     *
     * @param hasReport      是否已拉到过快照
     * @param version        模块版本（可为 null / 空）
     * @param generatedAtText 已格式化的快照时间；为空表示无有效时间
     * @param error          当前错误（可为 null）
     * @param loading        是否正在读取
     */
    public static String statusSummary(boolean hasReport, String version, String generatedAtText,
                                       String error, boolean loading) {
        String ver = "v" + (version == null || version.trim().isEmpty() ? "未知" : version.trim());
        if (!hasReport && error != null) return "模块版本未知·" + error;
        if (!hasReport && loading) return "模块版本读取中…";
        if (!hasReport) return "模块版本未知·请确认宿主已配对";
        if (error != null) return "模块版本" + ver + "·清除或刷新失败：" + error;
        return generatedAtText == null || generatedAtText.isEmpty()
                ? "模块版本" + ver
                : "模块版本" + ver + "·更新于 " + generatedAtText;
    }

    /** 空模块列表时的提示：区分首次失败、刷新失败、读取中、宿主离线和正常空态。 */
    public static String emptyHint(boolean hasReport, boolean online, String error, boolean loading) {
        if (error != null && !hasReport) return "取不到数据，无法判断";
        if (error != null) return "刷新失败，以下是上次数据";
        if (loading) return LOADING_TEXT;
        if (hasReport && !online) return "宿主离线，任务未执行";
        return "本次启动以来还没有模块跑过，或宿主刚重启";
    }

    /** 只有「还没拉到快照 + 有错误 + 当前空闲」时才显示就地重试按钮。 */
    public static boolean shouldShowRetry(boolean hasReport, String error, boolean loading, boolean clearing) {
        return !hasReport && error != null && !loading && !clearing;
    }

    /** 刷新按钮的无障碍描述。 */
    public static String refreshDescription(boolean busy) {
        return busy ? CLEARING_DESC : REFRESH_DESC;
    }

    /** 重试按钮文案。 */
    public static String retryText() {
        return RETRY_TEXT;
    }
}
