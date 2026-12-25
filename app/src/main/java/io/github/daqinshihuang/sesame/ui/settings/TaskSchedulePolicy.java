package io.github.daqinshihuang.sesame.ui.settings;

import java.util.List;

/**
 * 账号定时任务页（{@code MiuixTaskScheduleActivity}）的纯逻辑与文案。
 *
 * <p>这一页原先在主线程读写公共配置、点「删除」立即生效、返回键同步写盘且可重复提交；
 * 这里把加载/空状态文案、规则行格式、删除确认与删除目标判定收成一处，界面只负责渲染。
 */
public final class TaskSchedulePolicy {

    /** 账号与规则都要从公共配置文件读，读完之前不能先渲染「暂无账号」 */
    public static final String LOADING_TEXT = "正在读取账号列表…";
    public static final String EMPTY_TITLE = "暂无账号";
    public static final String EMPTY_HINT =
            "启动模块后会自动读取支付宝已登录账号；也可先在支付宝登录多个账号再回到本页，或点上方「刷新账号列表」。";
    /** 保存失败提示里的主语 */
    public static final String SAVE_FAILED_ITEM = "定时任务";

    private TaskSchedulePolicy() {
    }

    /** 规则行：「模块：时间1、时间2」 */
    public static String ruleLine(String groupName, String joinedTimes) {
        String name = groupName == null || groupName.trim().isEmpty() ? "未知模块" : groupName.trim();
        String times = joinedTimes == null ? "" : joinedTimes;
        return name + "：" + times;
    }

    public static String deleteConfirmTitle() {
        return "删除定时任务";
    }

    public static String deleteConfirmText(String accountName, String groupName, List<String> times) {
        String account = accountName == null || accountName.trim().isEmpty() ? "该账号" : accountName.trim();
        String group = groupName == null || groupName.trim().isEmpty() ? "该模块" : groupName.trim();
        String joined = joinTimes(times);
        String body = "账号：" + account + "\n模块：" + group;
        if (!joined.isEmpty()) {
            body = body + "\n时间：" + joined;
        }
        return body + "\n删除后不再按该规则执行。";
    }

    public static String deleteConfirmLabel() {
        return "删除";
    }

    public static String deleteCancelLabel() {
        return "取消";
    }

    public static String deleteDoneToast(String groupName) {
        String group = groupName == null || groupName.trim().isEmpty() ? "" : "「" + groupName.trim() + "」的";
        return "已删除" + group + "定时任务";
    }

    /** 删除中的按钮禁用键：账号 + 模块，避免同一行重复点击 */
    public static String targetKey(String uid, String groupCode) {
        return (uid == null ? "" : uid) + "|" + (groupCode == null ? "" : groupCode);
    }

    public static boolean isSameAccount(String uid, String targetUid) {
        return uid == null ? targetUid == null : uid.equals(targetUid);
    }

    public static boolean isSameRule(String uid, String groupCode, String targetUid, String targetGroupCode) {
        return isSameAccount(uid, targetUid)
                && (groupCode == null ? targetGroupCode == null : groupCode.equals(targetGroupCode));
    }

    /** 只有用户「从没勾选变成勾选」才把焦点移到时间输入框；回填已勾选项不抢焦点 */
    public static boolean shouldRequestFocus(boolean wasChecked, boolean nowChecked) {
        return !wasChecked && nowChecked;
    }

    private static String joinTimes(List<String> times) {
        if (times == null || times.isEmpty()) return "";
        StringBuilder builder = new StringBuilder();
        for (String time : times) {
            if (time == null || time.trim().isEmpty()) continue;
            if (builder.length() > 0) builder.append("、");
            builder.append(time.trim());
        }
        return builder.toString();
    }
}
