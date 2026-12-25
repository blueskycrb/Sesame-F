package io.github.daqinshihuang.sesame.model.task;

import org.json.JSONObject;

/**
 * 任务状态归一、领奖去重与展示文案清洗的统一策略。
 * <p>各业务模块（森林、庄园、农场、海洋、物种、推广任务）的任务状态字段命名并不完全一致：
 * 有的只认 {@code FINISHED}，有的把待领奖写成 {@code TO_RECEIVE}，还有 {@code RECEIVE_SUCCESS}
 * 等已领终态。旧代码在各模块里各写一套字符串比较，遇到未知状态时要么直接发领奖请求
 * （服务端回失败、日志刷屏），要么 {@code valueOf} 抛异常打断整列任务。
 * <p>这里集中给出判定与去重键，模块只负责调用，不再各自维护口径。
 */
public final class TaskRewardPolicy {

    /** 展示标题最大长度（避免畸形长标题把日志/配置页撑爆） */
    public static final int TITLE_MAX = 24;

    private static final String[] CLAIMABLE = {"FINISHED", "TO_RECEIVE", "WAIT_RECEIVE", "CAN_RECEIVE"};
    private static final String[] RECEIVED = {"RECEIVED", "RECEIVE_SUCCESS", "ALREADY_RECEIVE"};
    private static final String[] CLOSED = {"EXPIRED", "INVALID", "CLOSED", "CANCELED", "CANCELLED"};

    private TaskRewardPolicy() {
    }

    /** 状态归一：去空白并转大写；null 视为空串。 */
    public static String normalizeStatus(String raw) {
        return raw == null ? "" : raw.trim().toUpperCase();
    }

    /** 是否可领奖（已完成但未领）。未知状态一律返回 false，避免盲发领奖请求。 */
    public static boolean isClaimable(String raw) {
        String status = normalizeStatus(raw);
        for (String item : CLAIMABLE) {
            if (item.equals(status)) {
                return true;
            }
        }
        return false;
    }

    /** 是否待做（仅 TODO；推广任务的报名/完成态由 {@link #promoActions(String)} 处理）。 */
    public static boolean isTodo(String raw) {
        return "TODO".equals(normalizeStatus(raw));
    }

    /** 是否已领取（终态）。 */
    public static boolean isReceived(String raw) {
        String status = normalizeStatus(raw);
        for (String item : RECEIVED) {
            if (item.equals(status)) {
                return true;
            }
        }
        return false;
    }

    /** 是否过期/失效等终结态。 */
    public static boolean isClosed(String raw) {
        String status = normalizeStatus(raw);
        for (String item : CLOSED) {
            if (item.equals(status)) {
                return true;
            }
        }
        return false;
    }

    /** 是否终态（已领或已失效）：终态不再尝试完成、不再领奖。 */
    public static boolean isTerminal(String raw) {
        return isReceived(raw) || isClosed(raw);
    }

    /**
     * 推广任务的阶段动作序列（按执行顺序返回 signup / send / receive 的组合）。
     * <ul>
     *   <li>{@code NONE_SIGNUP}：先报名，再完成；完成后的领奖由调用方重查状态决定</li>
     *   <li>{@code SIGNUP_COMPLETE}：已报名，直接完成</li>
     *   <li>{@code TO_RECEIVE}：直接领奖</li>
     *   <li>其他：空数组，不做任何触发</li>
     * </ul>
     */
    public static String[] promoActions(String raw) {
        String status = normalizeStatus(raw);
        if ("NONE_SIGNUP".equals(status)) {
            return new String[]{"signup", "send"};
        }
        if ("SIGNUP_COMPLETE".equals(status)) {
            return new String[]{"send"};
        }
        if ("TO_RECEIVE".equals(status)) {
            return new String[]{"receive"};
        }
        return new String[0];
    }

    /** 推广任务单步动作是否合法。 */
    public static boolean isPromoAction(String action) {
        return "signup".equals(action) || "send".equals(action) || "receive".equals(action);
    }

    /** 按动作判断是否属于「提交后状态会异步推进、需要重查」的类型。 */
    public static boolean isPromoSubmitAction(String action) {
        return "signup".equals(action) || "send".equals(action);
    }

    /** 通用每日标记键：{@code taskReward::module::action} */
    public static String dailyFlag(String module, String action) {
        return "taskReward::daily::" + cleanPart(module) + "::" + cleanPart(action);
    }

    /** 单个任务的当日领奖去重键：{@code taskReward::claim::module::id} */
    public static String claimFlag(String module, String taskId) {
        return "taskReward::claim::" + cleanPart(module) + "::" + cleanPart(taskId);
    }

    /** 清洗展示标题：去控制字符与空白、截断到 {@link #TITLE_MAX}，空则回退 taskId。 */
    public static String displayTitle(String raw, String fallback) {
        String cleaned = sanitize(raw);
        if (cleaned.isEmpty()) {
            cleaned = sanitize(fallback);
        }
        if (cleaned.isEmpty()) {
            return "未命名任务";
        }
        return cleaned.length() > TITLE_MAX ? cleaned.substring(0, TITLE_MAX) : cleaned;
    }

    /** 清洗业务标识：只保留字母、数字、下划线、点、横线与冒号，其他替换为下划线。 */
    public static String cleanPart(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) {
            return "unknown";
        }
        StringBuilder builder = new StringBuilder(value.length());
        for (int i = 0; i < value.length() && builder.length() < 48; i++) {
            char c = value.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                    || c == '_' || c == '-' || c == '.' || c == ':') {
                builder.append(c);
            } else {
                builder.append('_');
            }
        }
        return builder.length() == 0 ? "unknown" : builder.toString();
    }

    /** 布尔型签到字段兼容：true / "true" / "Y" / "1" / "SIGNED" 均视为已签。 */
    public static boolean isSigned(Object raw) {
        if (raw instanceof Boolean) {
            return (Boolean) raw;
        }
        if (raw == null) {
            return false;
        }
        String value = normalizeStatus(String.valueOf(raw));
        return "TRUE".equals(value) || "Y".equals(value) || "1".equals(value) || "SIGNED".equals(value);
    }

    /** 安全解析 JSON 对象字符串：空白、坏 JSON 返回 null，不抛异常。 */
    public static JSONObject parseObject(String raw) {
        if (raw == null) {
            return null;
        }
        String text = raw.trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            return new JSONObject(text);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 精简控制字符并压缩空白；保留正常中文与标点。 */
    private static String sanitize(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder(raw.length());
        boolean lastSpace = false;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c < 0x20 || c == 0x7f) {
                continue;
            }
            if (Character.isWhitespace(c)) {
                if (!lastSpace && builder.length() > 0) {
                    builder.append(' ');
                    lastSpace = true;
                }
                continue;
            }
            builder.append(c);
            lastSpace = false;
        }
        return builder.toString().trim();
    }
}
