package io.github.daqinshihuang.sesame.model.normal.answerAI;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class AnswerAICommandGuardTest {

    private static JSONObject json(String s) throws Exception {
        return new JSONObject(s);
    }

    private static JSONObject opJson(int actionCount, boolean withEnable) throws Exception {
        JSONArray actions = new JSONArray();
        for (int i = 0; i < actionCount; i++) {
            JSONObject a = new JSONObject().put("model", "Model" + i).put("field", "f" + i);
            if (withEnable) {
                a.put("enable", true);
            }
            actions.put(a);
        }
        return new JSONObject().put("handled", true).put("operation", true)
                .put("reply", "").put("actions", actions);
    }

    @Test
    public void parseResponseSingleJson() throws Exception {
        JSONObject jo = AnswerAICommandGuard.parseResponse(
                "{\"handled\":true,\"operation\":false,\"reply\":\"当前开启\"}");
        assertNotNull(jo);
        assertTrue(jo.getBoolean("handled"));
        assertFalse(jo.getBoolean("operation"));
    }

    @Test
    public void parseResponseFencedAndProse() throws Exception {
        JSONObject jo = AnswerAICommandGuard.parseResponse(
                "好的，结果如下：\n```json\n{\"handled\":true,\"operation\":true,\"actions\":[]}\n```\n请查收");
        assertNotNull(jo);
        assertTrue(jo.getBoolean("operation"));
    }

    @Test
    public void parseResponseTakesLastValidObject() throws Exception {
        JSONObject jo = AnswerAICommandGuard.parseResponse(
                "示例 {\"handled\":true,\"operation\":false,\"reply\":\"示例\"} "
                        + "真正答案 {\"handled\":true,\"operation\":false,\"reply\":\"真正\"}");
        assertNotNull(jo);
        assertEquals("真正", jo.getString("reply"));
    }

    @Test
    public void parseResponseSkipsObjectsWithoutShape() throws Exception {
        JSONObject jo = AnswerAICommandGuard.parseResponse(
                "{\"foo\":1} {\"handled\":true} {\"handled\":true,\"operation\":false,\"reply\":\"ok\"}");
        assertNotNull(jo);
        assertEquals("ok", jo.getString("reply"));
    }

    @Test
    public void parseResponseHandlesBracesInStrings() throws Exception {
        JSONObject jo = AnswerAICommandGuard.parseResponse(
                "{\"handled\":true,\"operation\":false,\"reply\":\"用 {大括号} 测试\"}");
        assertNotNull(jo);
        assertEquals("用 {大括号} 测试", jo.getString("reply"));
    }

    @Test
    public void parseResponseNullForInvalid() throws Exception {
        assertNull(AnswerAICommandGuard.parseResponse(null));
        assertNull(AnswerAICommandGuard.parseResponse(""));
        assertNull(AnswerAICommandGuard.parseResponse("没有 JSON"));
        assertNull(AnswerAICommandGuard.parseResponse("{\"handled\":true}"));
        assertNull(AnswerAICommandGuard.parseResponse("{broken"));
    }

    @Test
    public void decideIgnoreCases() throws Exception {
        assertTrue(AnswerAICommandGuard.decide(null, "开启森林", 16).isIgnore());
        assertTrue(AnswerAICommandGuard.decide(
                json("{\"handled\":false,\"operation\":true}"), "开启森林", 16).isIgnore());
        assertTrue(AnswerAICommandGuard.decide(
                json("{\"handled\":true}"), "开启森林", 16).isIgnore());
    }

    @Test
    public void decideQueryReply() throws Exception {
        AnswerAICommandGuard.Verdict v = AnswerAICommandGuard.decide(
                json("{\"handled\":true,\"operation\":false,\"reply\":\" 当前森林已开启 \"}"),
                "森林开了吗", 16);
        assertTrue(v.isQuery());
        assertEquals("当前森林已开启", v.reply);
    }

    @Test
    public void decideEmptyQueryReplyIsIgnored() throws Exception {
        AnswerAICommandGuard.Verdict v = AnswerAICommandGuard.decide(
                json("{\"handled\":true,\"operation\":false,\"reply\":\"  \"}"), "你好", 16);
        assertTrue(v.isIgnore());
    }

    @Test
    public void decideRejectsQueryWithActions() throws Exception {
        JSONObject jo = json("{\"handled\":true,\"operation\":false,\"reply\":\"x\"}")
                .put("actions", new JSONArray().put(new JSONObject().put("model", "M")));
        AnswerAICommandGuard.Verdict v = AnswerAICommandGuard.decide(jo, "森林开了吗", 16);
        assertTrue(v.isReject());
        assertEquals(AnswerAICommandGuard.MSG_INCONSISTENT, v.reply);
    }

    @Test
    public void decideRejectsModificationQuestionAnsweredAsQuery() throws Exception {
        AnswerAICommandGuard.Verdict v = AnswerAICommandGuard.decide(
                json("{\"handled\":true,\"operation\":false,\"reply\":\"\"}"), "帮我关闭森林", 16);
        assertTrue(v.isReject());
        assertEquals(AnswerAICommandGuard.MSG_NEED_SPECIFIC, v.reply);
    }

    @Test
    public void decideRejectsQuestionAsAuthorization() throws Exception {
        AnswerAICommandGuard.Verdict v = AnswerAICommandGuard.decide(opJson(1, true), "要不要开启森林？", 16);
        assertTrue(v.isReject());
        assertEquals(AnswerAICommandGuard.MSG_QUERY_NOT_AUTH, v.reply);
    }

    @Test
    public void decideRejectsOperationWithoutActions() throws Exception {
        AnswerAICommandGuard.Verdict v = AnswerAICommandGuard.decide(
                json("{\"handled\":true,\"operation\":true,\"actions\":[]}"), "开启森林", 16);
        assertTrue(v.isReject());
        assertEquals(AnswerAICommandGuard.MSG_NEED_SPECIFIC, v.reply);
    }

    @Test
    public void decideRejectsTooManyActions() throws Exception {
        AnswerAICommandGuard.Verdict v = AnswerAICommandGuard.decide(
                opJson(3, true), "开启森林", 2);
        assertTrue(v.isReject());
        assertEquals("too_many_actions", v.reason);
        assertEquals("未执行：AI 返回的动作过多（超过2项）。", v.reply);
        assertTrue(v.reply.contains("超过2项"));
    }

    @Test
    public void decideRejectsAllInvalidActions() throws Exception {
        AnswerAICommandGuard.Verdict v = AnswerAICommandGuard.decide(
                opJson(2, false), "开启森林", 16);
        assertTrue(v.isReject());
        assertEquals(AnswerAICommandGuard.MSG_INVALID_ACTIONS, v.reply);
    }

    @Test
    public void decideAcceptsOperation() throws Exception {
        AnswerAICommandGuard.Verdict v = AnswerAICommandGuard.decide(
                opJson(2, true), "关闭森林", 16);
        assertTrue(v.isOperation());
        assertEquals(2, v.actions.size());
        assertEquals("Model0", v.actions.get(0).model);
        assertTrue(v.actions.get(0).enable);
    }

    @Test
    public void cleanActionsFiltersAndNormalizes() throws Exception {
        JSONArray actions = new JSONArray();
        actions.put(new JSONObject().put("model", " AntForest ").put("field", " enable ").put("enable", false));
        actions.put(new JSONObject().put("model", "AnswerAI").put("field", "").put("enable", true));
        actions.put(new JSONObject().put("model", "").put("field", "x").put("enable", true));
        actions.put(new JSONObject().put("model", "M1").put("field", "f").put("enable", "yes"));
        actions.put("not-object");
        actions.put(new JSONObject().put("model", "M2").put("field", "g").put("enable", true));
        List<AnswerAICommandGuard.Action> out = AnswerAICommandGuard.cleanActions(actions);
        assertEquals(2, out.size());
        assertEquals("AntForest", out.get(0).model);
        assertEquals("", out.get(0).field);
        assertFalse(out.get(0).enable);
        assertEquals("M2", out.get(1).model);
    }

    @Test
    public void cleanActionsDeduplicatesLastWins() throws Exception {
        JSONArray actions = new JSONArray();
        actions.put(new JSONObject().put("model", "M").put("field", "f").put("enable", true));
        actions.put(new JSONObject().put("model", "M").put("field", "f").put("enable", false));
        actions.put(new JSONObject().put("model", "N").put("field", "").put("enable", true));
        List<AnswerAICommandGuard.Action> out = AnswerAICommandGuard.cleanActions(actions);
        assertEquals(2, out.size());
        assertEquals("M", out.get(0).model);
        assertFalse(out.get(0).enable);
        assertEquals("N", out.get(1).model);
    }

    @Test
    public void cleanActionsNullAndEmpty() throws Exception {
        assertTrue(AnswerAICommandGuard.cleanActions(null).isEmpty());
        assertTrue(AnswerAICommandGuard.cleanActions(new JSONArray()).isEmpty());
    }

    @Test
    public void queryAndIntentDetection() throws Exception {
        assertTrue(AnswerAICommandGuard.looksLikeQuery("要不要开启森林"));
        assertTrue(AnswerAICommandGuard.looksLikeQuery("是否已经关闭"));
        assertTrue(AnswerAICommandGuard.looksLikeQuery("怎么打开"));
        assertTrue(AnswerAICommandGuard.looksLikeQuery("?"));
        assertFalse(AnswerAICommandGuard.looksLikeQuery("开启森林"));
        assertFalse(AnswerAICommandGuard.looksLikeQuery(null));
        assertTrue(AnswerAICommandGuard.hasModificationIntent("帮我关闭森林"));
        assertTrue(AnswerAICommandGuard.hasModificationIntent("别开"));
        assertFalse(AnswerAICommandGuard.hasModificationIntent("你好"));
        assertFalse(AnswerAICommandGuard.hasModificationIntent(null));
    }

    @Test
    public void limitCatalogAndClipQuestion() throws Exception {
        assertEquals("abc", AnswerAICommandGuard.limitCatalog("abc", 10));
        String big = AnswerAICommandGuard.limitCatalog("abcdefghij", 4);
        assertEquals("abcd\n…（功能清单过长已截断）", big);
        assertEquals("", AnswerAICommandGuard.limitCatalog(null, 10));
        assertEquals("abc", AnswerAICommandGuard.clipQuestion("abc", 10));
        assertEquals("abc", AnswerAICommandGuard.clipQuestion("abcdef", 3));
        assertEquals("", AnswerAICommandGuard.clipQuestion(null, 3));
    }
}
