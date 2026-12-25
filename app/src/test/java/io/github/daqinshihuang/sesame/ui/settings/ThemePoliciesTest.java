package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

public class ThemePoliciesTest {

    @Test
    public void resetPolicyPicksApplyActiveOrReapplyBindings() {
        assertTrue(ThemeResetPolicy.shouldApplyActive("builtin_classic", "builtin_classic"));
        assertFalse(ThemeResetPolicy.shouldApplyActive("builtin_classic", "import_a"));

        // 当前主题不是经典，但仅替换首页在用经典主题的绑定 → 需要重新套用绑定
        assertTrue(ThemeResetPolicy.shouldReapplyBindings("import_a", "builtin_classic", true, "builtin_classic"));
        // 没有开启仅替换首页 → 无需处理
        assertFalse(ThemeResetPolicy.shouldReapplyBindings("import_a", "builtin_classic", false, "builtin_classic"));
        // 重置的是当前主题 → 交给 applyActive，不再重复套绑定
        assertFalse(ThemeResetPolicy.shouldReapplyBindings("builtin_classic", "builtin_classic", true, "builtin_classic"));
        // 重置的是其它导入主题 → 与经典绑定无关
        assertFalse(ThemeResetPolicy.shouldReapplyBindings("import_a", "import_b", true, "builtin_classic"));

        assertTrue(ThemeResetPolicy.confirmText("测试主题").contains("测试主题"));
        assertTrue(ThemeResetPolicy.confirmText("测试主题").contains("不可撤销"));
        assertTrue(ThemeResetPolicy.doneText("测试主题").contains("测试主题"));
    }

    @Test
    public void percentInputFiltersAndResolves() {
        assertEquals("123", PercentInputPolicy.filter("1 2a3"));
        assertEquals("123", PercentInputPolicy.filter("1234"));
        assertEquals("", PercentInputPolicy.filter(null));

        assertEquals(PercentInputPolicy.State.EMPTY, PercentInputPolicy.state("", 40, 300));
        assertEquals(PercentInputPolicy.State.EMPTY, PercentInputPolicy.state("abc", 40, 300));
        assertEquals(PercentInputPolicy.State.LOW, PercentInputPolicy.state("5", 40, 300));
        assertEquals(PercentInputPolicy.State.HIGH, PercentInputPolicy.state("999", 40, 300));
        assertEquals(PercentInputPolicy.State.OK, PercentInputPolicy.state("120", 40, 300));

        // 输入 5 → 生效 40，并给出提示
        assertEquals(40, PercentInputPolicy.resolve("5", 100, 40, 300));
        assertEquals(40, PercentInputPolicy.resolve("5", 100, 40, 300));
        assertEquals(300, PercentInputPolicy.resolve("999", 100, 40, 300));
        // 空输入退回滑块当前值（并钳制在范围内）
        assertEquals(100, PercentInputPolicy.resolve("", 100, 40, 300));
        assertEquals(200, PercentInputPolicy.resolve(null, 999, 40, 200));

        assertTrue(PercentInputPolicy.hint("5", 40, 300).contains("40%"));
        assertTrue(PercentInputPolicy.hint("999", 40, 300).contains("300%"));
        assertTrue(PercentInputPolicy.hint("", 40, 300).contains("40"));
        assertNull(PercentInputPolicy.hint("120", 40, 300));

        assertTrue(PercentInputPolicy.clampedToast("5", 40, 40, 300).contains("40%"));
        assertTrue(PercentInputPolicy.clampedToast("999", 300, 40, 300).contains("300%"));
        assertNull(PercentInputPolicy.clampedToast("120", 120, 40, 300));
    }

    @Test
    public void tempDirPolicyHonorsAgeAndInUse() {
        long now = 10_000_000L;
        long hour = ThemeTempPolicy.MAX_AGE_MS;
        assertTrue(ThemeTempPolicy.isTempDir(".tmp-abc"));
        assertTrue(ThemeTempPolicy.isTempDir(".old-abc"));
        assertFalse(ThemeTempPolicy.isTempDir("import_theme"));
        assertFalse(ThemeTempPolicy.isTempDir("."));

        assertTrue(ThemeTempPolicy.shouldDelete(".tmp-abc", now - hour - 1, now, false));
        assertFalse(ThemeTempPolicy.shouldDelete(".tmp-abc", now - hour + 1, now, false)); // 未满 1 小时保留
        assertFalse(ThemeTempPolicy.shouldDelete(".tmp-abc", now - hour - 1, now, true)); // 正在导入中
        assertFalse(ThemeTempPolicy.shouldDelete("theme_a", now - 10 * hour, now, false));
        assertFalse(ThemeTempPolicy.shouldDelete(".old-x", now - 1000, now, false));
        assertTrue(ThemeTempPolicy.describe(2).contains("2"));
        assertNull(ThemeTempPolicy.describe(0));
    }

    @Test
    public void keyPolicyPrunesOnlyUndeclaredThemeSettings() {
        Set<String> declared = new HashSet<>(Arrays.asList("floatingNav", "monet"));
        assertEquals("floatingNav", ThemeKeyPolicy.settingKeyOf("setting:builtin_classic|floatingNav", "builtin_classic"));
        assertNull(ThemeKeyPolicy.settingKeyOf("setting:import_a|monet", "builtin_classic"));
        assertNull(ThemeKeyPolicy.settingKeyOf("setting:builtin_classic|", "builtin_classic"));

        assertFalse(ThemeKeyPolicy.shouldPruneUndeclared("setting:import_a|monet", "import_a", declared));
        assertTrue(ThemeKeyPolicy.shouldPruneUndeclared("setting:import_a|glassLevel", "import_a", declared));
        assertFalse(ThemeKeyPolicy.shouldPruneUndeclared("font:import_a", "import_a", declared));
        // 声明的键集合缺失（无法判断）时保守不删
        assertFalse(ThemeKeyPolicy.shouldPruneUndeclared("setting:import_a|monet", "import_a", null));

        assertTrue(ThemeKeyPolicy.isKnownFontSection("font:import_a:home", "import_a", Arrays.asList("home", "logs")));
        assertFalse(ThemeKeyPolicy.isKnownFontSection("font:import_a:unknown", "import_a", Collections.singletonList("home")));
        assertFalse(ThemeKeyPolicy.isKnownFontSection("font:import_a", "import_a", Collections.singletonList("home")));
    }
}
