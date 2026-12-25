package io.github.daqinshihuang.sesame.data.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * 配置字段搜索索引（设置页全局搜索用）。
 * <p>基线 {@code buildFieldHits(query)} 在每次输入变化时重新遍历全部分组/模型，
 * 逐个字段调用 {@code isVisible()} 并对 name/code/description 各做一次 ignoreCase contains；
 * 字段数上百，输入「黑名单」四个字就会重复构建 4 次完整结果集。
 * <p>本类在首次搜索前把可见字段展平一次，并把三个检索字段预转小写；之后每次输入只做
 * 一次小写化 Query + 内存 contains 扫描，顺序与基线一致（分组顺序 → 模型顺序 → 字段顺序）。
 */
public final class ConfigSearchIndex<T> {

    private static final class Entry<T> {
        final T item;
        final String name;
        final String code;
        final String description;

        Entry(T item, String name, String code, String description) {
            this.item = item;
            this.name = name;
            this.code = code;
            this.description = description;
        }

        boolean matches(String query) {
            return name.contains(query) || code.contains(query) || description.contains(query);
        }
    }

    private final List<Entry<T>> entries = new ArrayList<>();

    public ConfigSearchIndex<T> add(T item, String name, String code, String description) {
        entries.add(new Entry<>(item, normalize(name), normalize(code), normalize(description)));
        return this;
    }

    /**
     * 按关键字过滤。空查询返回空列表（与设置页「未展开搜索时不展示命中」一致）。
     * 返回值保持加入顺序，调用方可直接渲染。
     */
    public List<T> search(String query) {
        String needle = normalize(query);
        if (needle.isEmpty()) {
            return Collections.emptyList();
        }
        List<T> result = new ArrayList<>();
        for (Entry<T> entry : entries) {
            if (entry.matches(needle)) {
                result.add(entry.item);
            }
        }
        ConfigMetrics.onSearch(result.size());
        return result;
    }

    public int size() {
        return entries.size();
    }

    /** 与 Kotlin {@code contains(ignoreCase = true)} 常用路径等价：统一转小写（Locale.ROOT）。 */
    static String normalize(String text) {
        if (text == null) {
            return "";
        }
        return text.toLowerCase(Locale.ROOT).trim();
    }
}
