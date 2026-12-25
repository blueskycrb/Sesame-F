package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 导入配置的字段级预检与结果摘要。
 *
 * <p>基线只检查顶层是否含 {@code modelFieldsMap}：空壳配置、或者不含任何字段的配置也会被直接写盘，
 * 随后 ConfigV2 按字段逐个复位；用户只看到「导入成功」，不知道导进了多少模型、多少字段。
 */
public final class ImportSummaryPolicy {

    private ImportSummaryPolicy() {
    }

    /** 模型或字段数为 0 视为无效配置，直接拒绝，不覆盖现有配置。 */
    public static boolean shouldReject(int modelCount, int fieldCount) {
        return modelCount <= 0 || fieldCount <= 0;
    }

    public static String emptyRejectText() {
        return "配置里没有任何字段，已取消导入";
    }

    public static String summary(int modelCount, int fieldCount) {
        return "配置包含 " + modelCount + " 个模型、" + fieldCount + " 个字段";
    }

    public static String acceptedText(String summary) {
        return "导入成功（" + summary + "），正在支付宝中生效";
    }
}
