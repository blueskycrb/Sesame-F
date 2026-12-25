package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 原生主题（Crystal 布局）配置页 / 设置页的展示与文案策略。
 *
 * <p>原生主题与 Miuix 主题两套界面各自维护一份页面代码，原生主题的账号列表一直沿用
 * 「遍历一个账号就 loadSelf 一次」的写法：{@code UserIdMap.loadSelf} 会清空全局 userMap
 * 再加载该账号，遍历列表时会把其它账号的数据清掉，也会在主线程反复读文件。
 * 账号标题 / 副标题 / 空提示、删除账号的文案与提示也各写一份，容易与主界面漂移。
 * 这里统一成纯函数，原生主题页只负责取值和拼装。
 */
public final class NativeTabPolicy {

    private NativeTabPolicy() {
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }

    /** 只显示昵称。旧版切号资料可能把脱敏登录名拼在昵称后面。 */
    public static String displayLabel(String nickname, String savedLabel, String uid) {
        String saved = trim(savedLabel).replaceFirst("\\([^()]*\\*[^()]*\\)$", "");
        for (String candidate : new String[]{trim(nickname), saved.trim()}) {
            if (candidate.isEmpty() || candidate.equals(uid) || candidate.equalsIgnoreCase("null")
                    || candidate.contains("@") || candidate.contains("***")
                    || candidate.matches("账号\\s*\\d+") || candidate.matches("[+()0-9 -]{7,}")) continue;
            return candidate;
        }
        return "昵称未同步";
    }

    private static String maskLogin(String raw) {
        String login = trim(raw);
        int at = login.indexOf('@');
        if (at > 0 && login.substring(at + 1).matches("[a-zA-Z0-9.-]+")) {
            String local = login.substring(0, at);
            int n = local.length();
            int keep = n >= 6 ? 2 : n >= 3 ? 1 : 0;
            return local.substring(0, keep) + "****" + local.substring(n - keep) + login.substring(at);
        }
        String phone = login.replaceAll("[() -]", "").replaceFirst("^(?:\\+86|0086)", "");
        if (phone.matches("1[0-9*]{10}")) {
            return phone.substring(0, 3) + "****" + phone.substring(7);
        }
        if (phone.matches("\\+?[0-9]{7,15}")) return "****" + phone.substring(phone.length() - 4);
        return "";
    }

    public static String accountSummary(int number, String loginId, String selfAccount) {
        return number + "：" + maskedLogin(loginId, selfAccount);
    }

    public static String maskedLogin(String loginId, String selfAccount) {
        String masked = maskLogin(loginId);
        if (masked.isEmpty()) masked = maskLogin(selfAccount);
        return masked.isEmpty() ? "登录账号未同步" : masked;
    }

    /** 编号和角色仅用于展示，主号按 UID 绑定，避免账号重排后错位。 */
    public static String displaySummary(String numbered, boolean showNumber, String uid, String primaryUid) {
        String text = showNumber ? numbered : numbered.replaceFirst("^[0-9]+：", "");
        if (trim(primaryUid).isEmpty()) return text;
        return (primaryUid.equals(uid) ? "主号 · " : "小号 · ") + text;
    }

    public static String accountCountLabel(int count) {
        return "支付宝 · 共 " + count + " 个账号";
    }

    /** 一个账号都没同步到时，说明原因，避免用户以为模块读不到账号。 */
    public static String emptyAccountsHint() {
        return "尚未同步到支付宝账号：先在支付宝登录，并让模块运行一次";
    }

    /** 宿主运行中删除账号会被注入进程立即重建，直接拒绝并说明。 */
    public static String hostRunningHint() {
        return "支付宝正在运行，请先在系统里强制停止支付宝，再删除账号";
    }

    public static String deleteTitle() {
        return "删除账号";
    }

    /** 删除确认里的展示名：副标题为空时只显示标题，否则「标题（副标题）」。 */
    public static String deleteDisplay(String label, String summary) {
        String base = label == null ? "" : label;
        String sub = trim(summary);
        return sub.isEmpty() ? base : base + "（" + sub + "）";
    }

    public static String deleteConfirmText(String display) {
        return "将删除 " + display + " 的配置、状态与备份，无法恢复。该账号下次登录时会重新出现，并从默认配置开始。";
    }

    public static String deleteSuccessText(String label) {
        return "已删除账号 " + label;
    }

    public static String deleteFailedText() {
        return "删除失败，请检查存储权限";
    }
}
