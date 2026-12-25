package io.github.daqinshihuang.sesame.model.normal.answerAI;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 「AI答」自然语言控制命令的守卫：AI 响应 JSON 的健壮提取、决策判定、动作清洗与上限。
 *
 * <p>现状问题（answerAI/ 模块）：
 * <ul>
 *   <li>{@code AnswerAI.parseJsonObject} 取「第一个 '{' 到最后一个 '}'」：模型若先回显提示词
 *       示例再输出真答案（两个 JSON），拼出来的整段不是合法 JSON，命令直接失效；</li>
 *   <li>{@code executeCommandByAI} 对 {@code actions} 数组长度没有任何上限，
 *       模型跑偏或被提示注入返回几百条动作时会全量执行；</li>
 *   <li>同一 (model, field) 的重复动作不去重；{@code field="enable"} 这种保留字段未拦；
 *       {@code model="AnswerAI"} 未拦（虽然 applyAction 里过滤，但 matchedItems 会受影响）；</li>
 *   <li>「疑问句 / 修改意图」的关键词判定与规则通道各写一份（{@code looksLikeQuery}、
 *       {@code hasModificationIntent}），两处容易出现判定不一致；</li>
 *   <li>功能清单没有长度上限，功能越多 prompt 越长，token 成本与超时风险越高。</li>
 * </ul>
 *
 * <p>本类只做纯解析与纯规则判定，不访问配置/模型列表（白名单校验由宿主用返回的 Action 完成），
 * 无 Android / Xposed 依赖。
 */
public final class AnswerAICommandGuard {

    private AnswerAICommandGuard() {
    }

    /** 单次命令最多接受的动作条数。 */
    public static final int DEFAULT_MAX_ACTIONS = 16;
    /** 功能清单最大字符数（超出截断，控制 prompt 体积）。 */
    public static final int DEFAULT_MAX_CATALOG_CHARS = 12_000;
    /** 用户问题最大字符数（超出截断）。 */
    public static final int DEFAULT_MAX_QUESTION_CHARS = 500;

    /** 拒绝/忽略时的提示文案（与原实现保持一致）。 */
    public static final String MSG_QUERY_NOT_AUTH = "未执行：疑问句不构成修改授权。";
    public static final String MSG_INCONSISTENT = "未执行：AI 响应的查询类型与开关动作不一致。";
    public static final String MSG_NEED_SPECIFIC = "未执行：请明确要修改的具体模块和功能。";
    public static final String MSG_INVALID_ACTIONS = "未执行：AI 返回的动作缺少模型代码或开关状态。";
    public static final String MSG_CODE_MISMATCH = "未执行：AI 返回的功能代码与本地配置不完全匹配。";

    /** 命令决策类型。 */
    public enum Decision {
        /** 仅查询/解释，直接回复 reply。 */
        QUERY,
        /** 需要修改配置，按 actions 执行。 */
        OPERATION,
        /** 明确拒绝（给出提示文案，不执行任何动作）。 */
        REJECT,
        /** 与功能开关无关，交给上层返回 null。 */
        IGNORE
    }

    /** 清洗后的单个动作：model 为模型简单类名，field 为空串表示模型总开关。 */
    public static final class Action {
        public final String model;
        public final String field;
        public final boolean enable;

        public Action(String model, String field, boolean enable) {
            this.model = model == null ? "" : model.trim();
            this.field = field == null ? "" : field.trim();
            this.enable = enable;
        }
    }

    /** 决策结果。 */
    public static final class Verdict {
        public final Decision decision;
        public final String reason;
        public final String reply;
        public final List<Action> actions;

        Verdict(Decision decision, String reason, String reply, List<Action> actions) {
            this.decision = decision;
            this.reason = reason == null ? "" : reason;
            this.reply = reply == null ? "" : reply;
            this.actions = actions == null ? Collections.<Action>emptyList()
                    : Collections.unmodifiableList(actions);
        }

        public boolean isOperation() {
            return decision == Decision.OPERATION;
        }

        public boolean isReject() {
            return decision == Decision.REJECT;
        }

        public boolean isIgnore() {
            return decision == Decision.IGNORE;
        }

        public boolean isQuery() {
            return decision == Decision.QUERY;
        }
    }

    /**
     * 从模型回复里提取最后一个同时含布尔 {@code handled} 与布尔 {@code operation} 的 JSON 对象。
     * 支持裸 JSON、markdown 围栏、以及「示例 JSON + 真答案 JSON」多段输出；找不到返回 null。
     */
    public static JSONObject parseResponse(String text) {
        if (text == null || text.trim().isEmpty()) {
            return null;
        }
        JSONObject last = null;
        for (JSONObject json : AnswerAIResultPolicy.extractJsonObjects(text)) {
            if (json.opt("handled") instanceof Boolean && json.opt("operation") instanceof Boolean) {
                last = json;
            }
        }
        return last;
    }

    /**
     * 根据 AI 响应 JSON 与用户原话做决策（不含本地 model/field 白名单校验）。
     * 规则与 AnswerAI 原实现一致：疑问句不构成授权、查询不得带动作、修改必须有动作。
     */
    public static Verdict decide(JSONObject response, String question, int maxActions) {
        if (response == null) {
            return new Verdict(Decision.IGNORE, "no_json", "", null);
        }
        if (!(response.opt("handled") instanceof Boolean) || !Boolean.TRUE.equals(response.opt("handled"))
                || !(response.opt("operation") instanceof Boolean)) {
            return new Verdict(Decision.IGNORE, "not_handled", "", null);
        }
        boolean operation = Boolean.TRUE.equals(response.opt("operation"));
        String reply = response.optString("reply", "").trim();
        JSONArray actions = response.optJSONArray("actions");
        int rawCount = actions == null ? 0 : actions.length();
        int limit = maxActions <= 0 ? DEFAULT_MAX_ACTIONS : maxActions;

        if (operation && looksLikeQuery(question)) {
            return new Verdict(Decision.REJECT, "query_not_auth", MSG_QUERY_NOT_AUTH, null);
        }
        if (!operation) {
            if (rawCount > 0) {
                return new Verdict(Decision.REJECT, "inconsistent", MSG_INCONSISTENT, null);
            }
            if (!looksLikeQuery(question) && hasModificationIntent(question)) {
                return new Verdict(Decision.REJECT, "need_specific", MSG_NEED_SPECIFIC, null);
            }
            if (reply.isEmpty()) {
                return new Verdict(Decision.IGNORE, "empty_reply", "", null);
            }
            return new Verdict(Decision.QUERY, "query", reply, null);
        }
        if (rawCount == 0) {
            return new Verdict(Decision.REJECT, "no_action", MSG_NEED_SPECIFIC, null);
        }
        if (rawCount > limit) {
            return new Verdict(Decision.REJECT, "too_many_actions",
                    "未执行：AI 返回的动作过多（超过" + limit + "项）。", null);
        }
        List<Action> cleaned = cleanActions(actions);
        if (cleaned.isEmpty()) {
            return new Verdict(Decision.REJECT, "invalid_actions", MSG_INVALID_ACTIONS, null);
        }
        return new Verdict(Decision.OPERATION, "operation", reply, cleaned);
    }

    /**
     * 清洗动作数组：只保留带非空 model、布尔 enable 的条目；{@code field="enable"} 归一为总开关；
     * 过滤 {@code AnswerAI} 自身；同一 (model, field) 去重且后写覆盖先写（保持首次出现顺序）。
     */
    public static List<Action> cleanActions(JSONArray actions) {
        if (actions == null || actions.length() == 0) {
            return Collections.emptyList();
        }
        Map<String, Action> unique = new LinkedHashMap<>();
        for (int i = 0; i < actions.length(); i++) {
            JSONObject item = actions.optJSONObject(i);
            if (item == null) {
                continue;
            }
            String model = item.optString("model", "").trim();
            if (model.isEmpty() || "AnswerAI".equals(model)) {
                continue;
            }
            if (!(item.opt("enable") instanceof Boolean)) {
                continue;
            }
            String field = item.optString("field", "").trim();
            if ("enable".equalsIgnoreCase(field)) {
                field = "";
            }
            boolean enable = Boolean.TRUE.equals(item.opt("enable"));
            unique.put(model + "\u0001" + field, new Action(model, field, enable));
        }
        return new ArrayList<>(unique.values());
    }

    /** 疑问句/咨询句式判定：命中任意关键词即视为咨询而非修改授权。 */
    public static boolean looksLikeQuery(String text) {
        if (text == null) {
            return false;
        }
        return containsAny(text, "要不要", "是否", "是不是", "能否", "能不能", "可不可以",
                "怎么", "如何", "吗", "？", "?");
    }

    /** 是否包含明确的修改意图词。 */
    public static boolean hasModificationIntent(String text) {
        if (text == null) {
            return false;
        }
        return containsAny(text, "开启", "打开", "启用", "关闭", "停用", "禁用", "开一下", "关一下",
                "帮我开", "帮我关", "别开", "别关", "不要开", "不要关");
    }

    /** 裁剪功能清单，防止 prompt 过长（保留前 maxChars 个字符并标注截断）。 */
    public static String limitCatalog(String catalog, int maxChars) {
        if (catalog == null) {
            return "";
        }
        int max = maxChars <= 0 ? DEFAULT_MAX_CATALOG_CHARS : maxChars;
        if (catalog.length() <= max) {
            return catalog;
        }
        return catalog.substring(0, max) + "\n…（功能清单过长已截断）";
    }

    /** 裁剪用户问题，避免超长输入把命令 prompt 撑大。 */
    public static String clipQuestion(String question, int maxChars) {
        if (question == null) {
            return "";
        }
        int max = maxChars <= 0 ? DEFAULT_MAX_QUESTION_CHARS : maxChars;
        if (question.length() <= max) {
            return question;
        }
        return question.substring(0, max);
    }

    private static boolean containsAny(String text, String... keys) {
        if (text == null) {
            return false;
        }
        for (String key : keys) {
            if (text.contains(key)) {
                return true;
            }
        }
        return false;
    }

    /** 小写归一（仅用于测试/日志）。 */
    static String lower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT);
    }
}
