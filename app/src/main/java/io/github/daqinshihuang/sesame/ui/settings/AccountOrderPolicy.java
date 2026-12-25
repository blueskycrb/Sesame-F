package io.github.daqinshihuang.sesame.ui.settings;

import java.util.List;

/**
 * 账号切换顺序页 / 多号切换页的纯逻辑与文案。
 *
 * <p>顺序页原先在组合期读盘、刷新回包直接覆盖本地未保存的拖动与勾选、返回键直接丢弃改动、
 * 显示编号只判「大于 0」；这里把「账号指纹、未保存判定、刷新差异、编号校验」与相关文案收成一处。
 */
public final class AccountOrderPolicy {

    /** 显示编号上限：四位数字足够区分账号，也更早挡住误输入的长串 */
    private static final int MAX_DISPLAY_NUMBER = 9999;

    private AccountOrderPolicy() {
    }

    /** 一行账号的指纹：顺序、显示编号、勾选状态任一变化都算不同。 */
    public static String accountKey(String uid, String loginId, String name, int displayNumber, boolean enabled) {
        return (uid == null ? "" : uid)
                + "|" + (loginId == null ? "" : loginId)
                + "|" + (name == null ? "" : name)
                + "|" + displayNumber
                + "|" + (enabled ? "1" : "0");
    }

    /** 本地是否还有未保存的修改（相对进入页面时的指纹快照）。 */
    public static boolean isDirty(List<String> original, List<String> current) {
        return !sameList(original, current);
    }

    /** 刷新回来的列表是否与进入页面时不同；不同才需要询问是否覆盖本地修改。 */
    public static boolean listChanged(List<String> original, List<String> current) {
        return !sameList(original, current);
    }

    /** 显示编号：只接受 1–9999 的纯数字，其余返回 null。 */
    public static Integer parseDisplayNumber(String input) {
        if (input == null) return null;
        String value = input.trim();
        if (value.isEmpty() || value.length() > 4) return null;
        for (int i = 0; i < value.length(); i++) {
            if (!Character.isDigit(value.charAt(i))) return null;
        }
        try {
            int number = Integer.parseInt(value);
            if (number < 1 || number > MAX_DISPLAY_NUMBER) return null;
            return number;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 刷新结果里补一句「本地修改还在」，避免用户以为被覆盖了。 */
    public static String withLocalKept(String tip) {
        return (tip == null ? "" : tip) + "（本地未保存的修改已保留）";
    }

    public static String refreshOverwriteTitle() {
        return "账号列表已更新";
    }

    public static String refreshOverwriteText(int size) {
        return "支付宝里读到的账号列表有变化（共 " + size + " 个），是否用新列表覆盖当前未保存的修改？";
    }

    public static String confirmOverwrite() {
        return "覆盖";
    }

    public static String keepLocal() {
        return "保留修改";
    }

    public static String discardTitle() {
        return "放弃修改？";
    }

    public static String discardText() {
        return "顺序、显示编号与勾选的修改还没有保存，返回将丢弃这些改动。";
    }

    public static String discardConfirm() {
        return "放弃";
    }

    public static String discardCancel() {
        return "继续编辑";
    }

    public static String saveSuccessToast() {
        return "保存成功！";
    }

    public static String saveEmptyToast() {
        return "账号列表为空，无需保存";
    }

    public static String removedToast() {
        return "已移除，点「保存」生效";
    }

    public static String checkedToast(boolean checked) {
        return checked ? "已勾选参与切号，点「保存」生效" : "已取消勾选，点「保存」生效";
    }

    public static String numberUpdatedToast() {
        return "显示编号已更新，点「保存」生效";
    }

    public static String displayNumberError() {
        return "请输入 1–9999 的整数";
    }

    /** 全局字段（切号开关等）写盘失败：值已回到磁盘上的旧值，不能再提示「已保存」。 */
    public static String globalSaveFailedToast() {
        return "保存失败，请检查存储权限";
    }

    private static boolean sameList(List<String> left, List<String> right) {
        if (left == null && right == null) return true;
        if (left == null || right == null) return false;
        if (left.size() != right.size()) return false;
        for (int i = 0; i < left.size(); i++) {
            String a = left.get(i);
            String b = right.get(i);
            if (a == null ? b != null : !a.equals(b)) return false;
        }
        return true;
    }
}
