package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LiquidGlassPolicyTest {

    @Test
    public void levelCodeValidationAndFallback() {
        assertTrue(LiquidGlassPolicy.isValidLevelCode(0));
        assertTrue(LiquidGlassPolicy.isValidLevelCode(1));
        assertTrue(LiquidGlassPolicy.isValidLevelCode(2));
        assertFalse(LiquidGlassPolicy.isValidLevelCode(-1));
        assertFalse(LiquidGlassPolicy.isValidLevelCode(3));
        assertEquals(1, LiquidGlassPolicy.safeLevelCode(9));
        assertEquals(0, LiquidGlassPolicy.safeLevelCode(0));
        assertEquals(2, LiquidGlassPolicy.safeLevelCode(2));
    }

    @Test
    public void effectiveLevelDowngradesUnsupportedAndLowEnd() {
        // 关闭与标准不受设备能力影响
        assertEquals(0, LiquidGlassPolicy.effectiveLevelCode(0, false, false));
        assertEquals(1, LiquidGlassPolicy.effectiveLevelCode(1, false, false));
        // 增强：设备支持且采样开启才保留
        assertEquals(2, LiquidGlassPolicy.effectiveLevelCode(2, true, true));
        // 不支持背景模糊 → 标准
        assertEquals(1, LiquidGlassPolicy.effectiveLevelCode(2, false, true));
        // 低端机不采样背景 → 标准
        assertEquals(1, LiquidGlassPolicy.effectiveLevelCode(2, true, false));
        // 非法码 → 标准
        assertEquals(1, LiquidGlassPolicy.effectiveLevelCode(7, true, true));
    }

    @Test
    public void fallbackHintDistinguishesCapabilityAndPerformance() {
        assertEquals("", LiquidGlassPolicy.fallbackHint(true, true));
        assertTrue(LiquidGlassPolicy.fallbackHint(false, true).contains("不支持背景模糊"));
        assertTrue(LiquidGlassPolicy.fallbackHint(false, false).contains("不支持背景模糊"));
        assertTrue(LiquidGlassPolicy.fallbackHint(true, false).contains("性能受限"));
    }

    @Test
    public void optionHintOnlyForDegradedCapability() {
        assertEquals("", LiquidGlassPolicy.optionHint("enhanced", true, true));
        assertEquals("", LiquidGlassPolicy.optionHint("standard", true, true));
        assertEquals("", LiquidGlassPolicy.optionHint("off", false, false));
        assertTrue(LiquidGlassPolicy.optionHint("enhanced", false, true).contains("按「标准」渲染"));
        assertTrue(LiquidGlassPolicy.optionHint("enhanced", true, false).contains("降级渲染"));
        assertTrue(LiquidGlassPolicy.optionHint("standard", false, true).contains("半透明渐变"));
    }

    @Test
    public void switchTextReflectsActualRendering() {
        assertEquals("已切换为「标准」", LiquidGlassPolicy.levelSwitchText("STANDARD", true, true));
        assertEquals("已切换为「关闭」", LiquidGlassPolicy.levelSwitchText("OFF", true, true));
        assertEquals("已切换为「增强」", LiquidGlassPolicy.levelSwitchText("ENHANCED", true, true));
        assertTrue(LiquidGlassPolicy.levelSwitchText("ENHANCED", false, true).contains("按「标准」渲染"));
        assertTrue(LiquidGlassPolicy.levelSwitchText("ENHANCED", true, false).contains("已降级渲染"));
        assertEquals("玻璃强度已切换为「强」", LiquidGlassPolicy.refractionSwitchText("强"));
        assertEquals("玻璃强度已切换为「中」", LiquidGlassPolicy.refractionSwitchText("  "));
    }

    @Test
    public void skipWriteOnlyWhenLoadedAndSameValue() {
        assertTrue(LiquidGlassPolicy.shouldSkipWrite(true, "ENHANCED", "ENHANCED"));
        assertFalse(LiquidGlassPolicy.shouldSkipWrite(true, "ENHANCED", "STANDARD"));
        assertFalse(LiquidGlassPolicy.shouldSkipWrite(false, "ENHANCED", "ENHANCED"));
        assertFalse(LiquidGlassPolicy.shouldSkipWrite(true, null, "ENHANCED"));
    }

    @Test
    public void labelsAndMessages() {
        assertEquals("标准", LiquidGlassPolicy.levelLabel("standard"));
        assertEquals("增强", LiquidGlassPolicy.levelLabel("ENHANCED"));
        assertEquals("关闭", LiquidGlassPolicy.levelLabel("off"));
        assertEquals("关闭", LiquidGlassPolicy.levelLabel(null));
        assertTrue(LiquidGlassPolicy.saveFailedText().contains("保存失败"));
        assertTrue(LiquidGlassPolicy.refractionUnsupportedText().contains("不生效"));
    }
}
