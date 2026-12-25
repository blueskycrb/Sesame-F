package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 设置 →「外观 → 主题 → 液态玻璃效果」与 MIUIX 液态玻璃框架的纯 JVM 策略。
 *
 * <p>把档位解析、降级原因、选项能力提示与切换反馈集中到一处：
 * 一个设备能不能真的跑真玻璃，取决于「系统版本 + RuntimeShader + 是否低端机」三件事，
 * 页面里再各写一份判断很容易出现「设置页说支持、渲染层已降级」的口径漂移。
 */
public final class LiquidGlassPolicy {

    public static final int LEVEL_OFF = 0;
    public static final int LEVEL_STANDARD = 1;
    public static final int LEVEL_ENHANCED = 2;

    public static final String FALLBACK_UNSUPPORTED =
            "当前设备不支持背景模糊（需 Android 13 及以上），已按「标准」渲染";
    public static final String FALLBACK_LOW_END =
            "当前设备性能受限，已降级为半透明玻璃渲染";
    public static final String SAVE_FAILED = "液态玻璃设置保存失败，已恢复原状态";
    public static final String REFRACTION_UNSUPPORTED = "当前设备不支持背景模糊，玻璃强度不生效";

    private LiquidGlassPolicy() {
    }

    /** 档位码是否合法（0 关闭 / 1 标准 / 2 增强）。 */
    public static boolean isValidLevelCode(int code) {
        return code >= LEVEL_OFF && code <= LEVEL_ENHANCED;
    }

    /** 非法档位码按「标准」保守处理，避免损坏的偏好把设备推到开销最高的增强档。 */
    public static int safeLevelCode(int code) {
        return isValidLevelCode(code) ? code : LEVEL_STANDARD;
    }

    /**
     * 实际生效档位：
     * - 关闭档保持关闭；
     * - 增强档在「不支持背景模糊」或「低端机不采样背景」时降为标准；
     * - 其余按原档位生效。
     */
    public static int effectiveLevelCode(int levelCode, boolean supported, boolean backdropSampling) {
        int code = safeLevelCode(levelCode);
        if (code == LEVEL_ENHANCED && !supported) return LEVEL_STANDARD;
        if (code == LEVEL_ENHANCED && !backdropSampling) return LEVEL_STANDARD;
        return code;
    }

    /** 增强档被降级时的原因提示；未降级返回空串。 */
    public static String fallbackHint(boolean supported, boolean backdropSampling) {
        if (!supported) return FALLBACK_UNSUPPORTED;
        if (!backdropSampling) return FALLBACK_LOW_END;
        return "";
    }

    /** 档位选择弹窗里的单选项补充说明；当前设备可直接支持时返回空串。 */
    public static String optionHint(String levelValue, boolean supported, boolean backdropSampling) {
        String value = levelValue == null ? "" : levelValue.trim();
        if ("enhanced".equalsIgnoreCase(value)) {
            if (!supported) return "当前设备不支持背景模糊，选择后按「标准」渲染";
            if (!backdropSampling) return "当前设备性能受限，选择后使用降级渲染";
            return "";
        }
        if ("standard".equalsIgnoreCase(value) && !supported) {
            return "当前设备不支持背景模糊，使用半透明渐变";
        }
        return "";
    }

    /** 切换档位后的反馈文案；降级场景直接说明实际渲染档位，避免用户以为设置没生效。 */
    public static String levelSwitchText(String levelName, boolean supported, boolean backdropSampling) {
        String name = levelName == null ? "" : levelName.trim();
        if ("ENHANCED".equalsIgnoreCase(name)) {
            if (!supported) return "已选择「增强」，当前设备不支持背景模糊，按「标准」渲染";
            if (!backdropSampling) return "已选择「增强」，当前设备性能受限，已降级渲染";
        }
        return "已切换为「" + levelLabel(name) + "」";
    }

    /** 玻璃强度切换成功文案。 */
    public static String refractionSwitchText(String label) {
        String safe = label == null || label.trim().isEmpty() ? "中" : label.trim();
        return "玻璃强度已切换为「" + safe + "」";
    }

    /** 档位未变化时不重复写盘：避免每次点同一个选项都整份 Preferences 落盘。 */
    public static boolean shouldSkipWrite(boolean loaded, String currentName, String nextName) {
        return loaded && currentName != null && currentName.equals(nextName);
    }

    public static String saveFailedText() {
        return SAVE_FAILED;
    }

    public static String refractionUnsupportedText() {
        return REFRACTION_UNSUPPORTED;
    }

    /** 档位枚举名或主题设置取值 → 中文标签。 */
    public static String levelLabel(String raw) {
        String value = raw == null ? "" : raw.trim();
        if ("STANDARD".equalsIgnoreCase(value) || "standard".equalsIgnoreCase(value)) return "标准";
        if ("ENHANCED".equalsIgnoreCase(value) || "enhanced".equalsIgnoreCase(value)) return "增强";
        return "关闭";
    }
}
