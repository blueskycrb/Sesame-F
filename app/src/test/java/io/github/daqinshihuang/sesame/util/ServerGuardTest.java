package io.github.daqinshihuang.sesame.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;

import io.github.daqinshihuang.sesame.util.idMap.UserIdMap;

public class ServerGuardTest {
    private static final String METHOD = "com.alipay.antfarm.receiveFarmTaskAward";
    private static final String NORMAL = "[{\"requestType\":\"NORMAL\",\"source\":\"H5\"}]";
    private static final String RPC = "[{\"requestType\":\"RPC\",\"source\":\"H5\"}]";
    private static final String BUSY = "{\"success\":false,\"resultCode\":\"102\",\"memo\":\"服务器正在开小差\"}";

    private Field uidField;
    private Object originalUid;
    private Map<String, Long> until;
    private Map<String, String> bodies;

    @Before
    @SuppressWarnings("unchecked")
    public void setUp() throws Exception {
        uidField = UserIdMap.class.getDeclaredField("currentUid");
        uidField.setAccessible(true);
        originalUid = uidField.get(null);
        until = (Map<String, Long>) staticField("INTERFACE_UNTIL");
        bodies = (Map<String, String>) staticField("INTERFACE_BODY");
        until.clear();
        bodies.clear();
    }

    @After
    public void tearDown() throws Exception {
        until.clear();
        bodies.clear();
        uidField.set(null, originalUid);
    }

    @Test
    public void busyCooldownIsScopedByAccountAndRequestType() throws Exception {
        long now = System.currentTimeMillis();
        setUid("account-a");
        String key = ServerGuard.busyKey(METHOD, NORMAL);
        until.put(key, now + 60_000L);
        bodies.put(key, BUSY);

        assertEquals(key, activeKey(NORMAL, now));
        assertNull("RPC 抽抽乐不应复用 NORMAL 饲料领奖冷却", activeKey(RPC, now));

        setUid("account-b");
        assertNull("其它账号不应继承账号 A 的 102 冷却", activeKey(NORMAL, now));
    }

    @Test
    public void legacyGlobalBusyIsIgnoredButThrottleStillBlocks() throws Exception {
        long now = System.currentTimeMillis();
        setUid("account-a");
        until.put(METHOD, now + 60_000L);
        bodies.put(METHOD, BUSY);
        assertNull(activeKey(NORMAL, now));

        bodies.put(METHOD, "{\"success\":false,\"error\":1009,\"errorMessage\":\"人气太旺啦\"}");
        assertEquals(METHOD, activeKey(NORMAL, now));
    }

    @Test
    public void replayMarkerOnlyChangesReturnedCopy() throws Exception {
        String replay = ServerGuard.replayBody(BUSY);

        assertTrue(ServerGuard.isReplay(new JSONObject(replay)));
        assertFalse(ServerGuard.isReplay(new JSONObject(BUSY)));
        assertFalse(BUSY.contains("serverGuardReplay"));
    }

    private String activeKey(String requestData, long now) throws Exception {
        Method method = ServerGuard.class.getDeclaredMethod("activeKey", String.class, String.class, long.class);
        method.setAccessible(true);
        return (String) method.invoke(null, METHOD, requestData, now);
    }

    private void setUid(String uid) throws Exception {
        uidField.set(null, uid);
    }

    private static Object staticField(String name) throws Exception {
        Field field = ServerGuard.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(null);
    }
}
