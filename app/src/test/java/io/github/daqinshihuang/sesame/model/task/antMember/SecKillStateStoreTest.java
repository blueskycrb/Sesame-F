package io.github.daqinshihuang.sesame.model.task.antMember;

import org.junit.Test;

import java.util.Arrays;
import java.util.LinkedHashSet;

import static org.junit.Assert.*;

/** 状态持久化：序列化往返、非法输入、换整点失效。 */
public class SecKillStateStoreTest {

    @Test
    public void roundTrip() {
        LinkedHashSet<String> ids = new LinkedHashSet<>(Arrays.asList("A1", "B2", "C3"));
        SecKillStateStore.State s = new SecKillStateStore.State(10, 3000L, true, 123456L, ids);
        String text = SecKillStateStore.serialize(s);
        SecKillStateStore.State back = SecKillStateStore.deserialize(text);
        assertNotNull(back);
        assertEquals(10, back.hour);
        assertEquals(3000L, back.offsetMs);
        assertTrue(back.known);
        assertEquals(123456L, back.syncedAt);
        assertEquals(ids, back.deadIds);
    }

    @Test
    public void sanitizesDelimitersInIds() {
        LinkedHashSet<String> ids = new LinkedHashSet<>(Arrays.asList("X|Y", "A,B"));
        String text = SecKillStateStore.serialize(new SecKillStateStore.State(20, 0, false, 0, ids));
        // 分隔符被清理，反序列化不应串成更多字段
        SecKillStateStore.State back = SecKillStateStore.deserialize(text);
        assertNotNull(back);
        assertEquals(2, back.deadIds.size());
        assertTrue(back.deadIds.contains("XY"));
        assertTrue(back.deadIds.contains("AB"));
    }

    @Test
    public void invalidInputReturnsNull() {
        assertNull(SecKillStateStore.deserialize(null));
        assertNull(SecKillStateStore.deserialize(""));
        assertNull(SecKillStateStore.deserialize("1|2"));        // 字段不足
        assertNull(SecKillStateStore.deserialize("x|2|1|3|"));   // hour 非数字
    }

    @Test
    public void sameHourGuard() {
        SecKillStateStore.State s = new SecKillStateStore.State(10, 0, false, 0, null);
        assertTrue(SecKillStateStore.sameHour(s, 10));
        assertFalse(SecKillStateStore.sameHour(s, 20));
        assertFalse(SecKillStateStore.sameHour(null, 10));
    }

    @Test
    public void serializeNullIsEmpty() {
        assertEquals("", SecKillStateStore.serialize(null));
    }
}
