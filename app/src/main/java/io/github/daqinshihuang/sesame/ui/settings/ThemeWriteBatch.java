package io.github.daqinshihuang.sesame.ui.settings;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 主题偏好写盘合并批次。
 *
 * <p>基线 {@code setSettingFor / setFontPercentFor / setUiPercentFor} 每次调用都
 * {@code prefs.edit().putX().apply()}：字体/缩放滑块拖动时每跨过一个整数就整份写一次文件，
 * 同一 tick 里的多次修改也各开一个 Editor。这里先在内存里按 key 合并（后写覆盖先写），
 * 由调用方延迟批量提交一次 {@code Editor.apply()}；值为 null 表示删除该 key。
 */
public final class ThemeWriteBatch {

    private final LinkedHashMap<String, Object> pending = new LinkedHashMap<>();

    /** 放入字符串值；value 为 null 时等价于删除。返回是否真的覆盖了不同内容。 */
    public synchronized boolean putString(String key, String value) {
        if (key == null) return false;
        if (value == null) return remove(key);
        Object previous = pending.get(key);
        boolean changed = !(previous instanceof String) || !value.equals(previous);
        pending.put(key, value);
        return changed;
    }

    /** 放入整数值。 */
    public synchronized boolean putInt(String key, int value) {
        if (key == null) return false;
        Object previous = pending.get(key);
        boolean changed = !(previous instanceof Integer) || ((Integer) previous) != value;
        pending.put(key, value);
        return changed;
    }

    /** 放入删除标记（drain 后对同 key 执行 remove）。 */
    public synchronized boolean remove(String key) {
        if (key == null) return false;
        boolean changed = !pending.containsKey(key) || pending.get(key) != null;
        pending.put(key, null);
        return changed;
    }

    /** 取出并清空当前批次（返回快照，值为 null 的 key 表示删除）。 */
    public synchronized Map<String, Object> drain() {
        LinkedHashMap<String, Object> copy = new LinkedHashMap<>(pending);
        pending.clear();
        return copy;
    }

    /** 丢弃未提交的修改（仅在确认要整体重写时使用）。 */
    public synchronized void discard() {
        pending.clear();
    }

    public synchronized int size() {
        return pending.size();
    }

    public synchronized boolean isEmpty() {
        return pending.isEmpty();
    }
}
