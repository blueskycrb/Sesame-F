package io.github.daqinshihuang.sesame.util;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class ActionDetailTest {
    @Test public void actualCostAndMissingCost() throws Exception {
        JSONObject data = new JSONObject().put("currentCost", 30);
        assertEquals("30g", ActionDetail.manure(new JSONObject().put("taobaoData", data.toString())));
        assertEquals("30g", ActionDetail.manure(new JSONObject().put("taobaoData", data)));
        assertEquals("未知", ActionDetail.manure(new JSONObject()));
        assertEquals("未知", ActionDetail.manure(null));
        assertEquals("30g", ActionDetail.manure(new JSONObject().put("taobaoData", "{}").put("currentCost", 30)));
        assertEquals("未知", ActionDetail.amount(null, "currentCost", "g"));
        assertEquals("0g", ActionDetail.amount(data.put("currentCost", 0), "currentCost", "g"));
    }
    @Test public void interruptionBeatsPendingAndSuccess() {
        String text = ActionDetail.summary("庄园", "异常中止", true, 3, "1秒", 2, 380);
        assertTrue(text.contains("异常中止"));
        assertFalse(text.contains("完成"));
        assertTrue(text.contains("380毫秒"));
        assertTrue(ActionDetail.summary("森林", null, true, 0, "0秒", 0, 0).contains("仍有待办"));
    }
}
