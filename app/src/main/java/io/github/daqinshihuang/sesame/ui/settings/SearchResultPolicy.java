package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 全局字段搜索结果的展示与筛选策略。
 *
 * <p>基线结果行的 summary 只有模型名，同名字段跨模块无法区分；也无法只看「改过的项」。
 */
public final class SearchResultPolicy {

    private SearchResultPolicy() {
    }

    /** 结果行标题：字段名，缺失时退回编码 */
    public static String title(String fieldName, String fieldCode) {
        if (fieldName != null && !fieldName.trim().isEmpty()) return fieldName.trim();
        return fieldCode == null ? "" : fieldCode;
    }

    /** 结果行摘要：「分组 · 模型名」，模型名为空时只显示分组 */
    public static String summary(String groupName, String modelName) {
        String group = groupName == null ? "" : groupName.trim();
        String model = modelName == null ? "" : modelName.trim();
        if (group.isEmpty()) return model;
        if (model.isEmpty()) return group;
        return group + " · " + model;
    }

    /** 是否包含在结果里：只看已修改时过滤掉默认值字段 */
    public static boolean shouldInclude(boolean fieldIsDefault, boolean onlyModified) {
        return !onlyModified || !fieldIsDefault;
    }

    public static String emptyHint() {
        return "无匹配字段";
    }

    public static String onlyModifiedLabel() {
        return "只看已修改项";
    }
}
