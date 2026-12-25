package io.github.daqinshihuang.sesame.ui.settings;

import java.util.List;
import java.util.Set;

/**
 * 主题设置键裁剪策略。
 * <p>覆盖导入同 id 主题后，旧主题声明过、新主题已不存在的设置键仍留在
 * sesame_theme_state 里；下次导入同 id 主题会直接继承这些旧值。
 * 读取时按「当前主题的 effectiveSettings 键集合」校验即可安全裁剪。
 */
public final class ThemeKeyPolicy {

    public static final String SETTING_PREFIX = "setting:";
    public static final String FONT_PREFIX = "font:";
    public static final String UI_PREFIX = "ui:";

    private ThemeKeyPolicy() {
    }

    /** 从 setting:&lt;prefId&gt;|&lt;key&gt; 取出 &lt;key&gt;；不匹配返回 null */
    public static String settingKeyOf(String fullKey, String prefId) {
        if (fullKey == null || prefId == null) return null;
        String head = SETTING_PREFIX + prefId + "|";
        if (!fullKey.startsWith(head)) return null;
        String key = fullKey.substring(head.length());
        return key.isEmpty() ? null : key;
    }

    /** 该 setting 键属于该主题、但当前主题包已不再声明它 → 应删除 */
    public static boolean shouldPruneUndeclared(String fullKey, String prefId, Set<String> declaredKeys) {
        String key = settingKeyOf(fullKey, prefId);
        if (key == null) return false;
        if (declaredKeys == null) return false;
        return !declaredKeys.contains(key);
    }

    /** 字体分段键 font:&lt;prefId&gt;:&lt;section&gt; 的 section 是否合法 */
    public static boolean isKnownFontSection(String fullKey, String prefId, List<String> sections) {
        if (fullKey == null || prefId == null || sections == null) return false;
        String head = FONT_PREFIX + prefId + ":";
        if (!fullKey.startsWith(head)) return false;
        return sections.contains(fullKey.substring(head.length()));
    }
}
