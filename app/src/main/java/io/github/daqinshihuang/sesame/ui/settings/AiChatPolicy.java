package io.github.daqinshihuang.sesame.ui.settings;

import java.util.List;

/**
 * AI 助手页的账号列表加载与文案策略。
 *
 * <p>AI 助手页进入 / 返回时都要重新列出可选账号，基线写法在 {@code onCreate} 里直接遍历配置目录、
 * 逐个调用 {@code UserIdMap.loadSelf(uid)}：既会在主线程反复读 {@code self.json}，
 * 又会把全局 userMap 清成只剩最后一个账号。加载完成前页面把所选账号当成「默认」显示、
 * 选择弹窗只有「默认」一项；空输入 / 忙碌 / 加载失败等提示也直接写死在回调里。
 * 这里把展示与文案收成纯函数，供页面只负责取值和线程切换。
 */
public final class AiChatPolicy {

    public static final String DEFAULT_TITLE = "默认";
    public static final String DEFAULT_SUMMARY = "使用默认配置，不对应具体账号";
    public static final String DEFAULT_CONFIG_NAME = "默认配置";
    public static final String LOADING_TITLE = "读取中…";
    public static final String PENDING_LIST_TEXT = "正在读取账号列表…";
    public static final String WELCOME_TEXT =
            "你好，我是 AI 助手。可以问我问题，也可以说“开启森林收集能量”。";

    private AiChatPolicy() {
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }

    /** 账号行副标题：「昵称：账号」；昵称缺失退回账号，再退回 userId（不出现空串 / 字面 null）。 */
    public static String accountSummary(String showName, String account, String userId) {
        String name = trim(showName);
        String acc = trim(account);
        String fallback = userId == null ? "" : userId;
        if (!name.isEmpty()) {
            return name + "：" + (acc.isEmpty() ? fallback : acc);
        }
        return acc.isEmpty() ? fallback : acc;
    }

    /**
     * 加载完成后当前所选账号是否已不存在（含被删除）：是则回退到默认配置。
     * 传入的是列表里所有账号的 userId（默认项以空串占位），null 视为空列表。
     */
    public static boolean shouldResetSelection(List<String> accountIds, String userId) {
        if (accountIds == null) return true;
        String uid = userId == null ? "" : userId;
        return !accountIds.contains(uid);
    }

    /** 读取代数已过期：期间又触发过一次刷新，结果不能再覆盖新列表。 */
    public static boolean isStale(int startedGeneration, int currentGeneration) {
        return startedGeneration != currentGeneration;
    }

    /** 切换账号后写入对话的说明。 */
    public static String switchMessage(String targetName) {
        String name = trim(targetName);
        if (name.isEmpty()) name = DEFAULT_CONFIG_NAME;
        return "已选择" + name + "，后续问答、指令与配置均使用该配置。";
    }

    public static String busyToast() {
        return "请等待当前请求完成";
    }

    public static String loadFailedToast() {
        return "账号配置加载失败";
    }

    public static String emptyInputToast() {
        return "请输入内容";
    }
}
