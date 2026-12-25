package io.github.daqinshihuang.sesame.data;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;

/** 只补齐当前版本没有输出的配置项，不合并字段值内部的列表或对象。 */
final class ConfigKeyPreserver {
    private ConfigKeyPreserver() {}

    static String merge(ObjectMapper mapper, String disk, String current) throws IOException {
        ObjectNode old = object(mapper, disk);
        ObjectNode next = object(mapper, current);
        boolean changed = copyMissing(old, next);
        JsonNode groups = old.get("modelFieldsMap");
        if (groups != null && groups.isObject()) {
            if (!next.path("modelFieldsMap").isObject()) throw new IOException("配置分组格式异常");
            ObjectNode output = (ObjectNode) next.get("modelFieldsMap");
            changed |= copyMissing((ObjectNode) groups, output);
            java.util.Iterator<String> names = groups.fieldNames();
            while (names.hasNext()) {
                String name = names.next();
                JsonNode before = groups.get(name);
                JsonNode after = output.get(name);
                if (before.isObject() && after.isObject() && before != after) {
                    changed |= copyMissing((ObjectNode) before, (ObjectNode) after);
                }
            }
        }
        return changed ? mapper.writerWithDefaultPrettyPrinter().writeValueAsString(next) : current;
    }

    /** 已知属性即使被用户清空也不恢复，只保留本版从未定义的顶层属性。 */
    static String keepExtensions(ObjectMapper mapper, String disk, String current, Class<?> type) throws IOException {
        ObjectNode old = object(mapper, disk);
        ObjectNode next = object(mapper, current);
        for (com.fasterxml.jackson.databind.introspect.BeanPropertyDefinition property :
                mapper.getDeserializationConfig().introspect(mapper.constructType(type)).findProperties()) {
            old.remove(property.getName());
        }
        return copyMissing(old, next) ? mapper.writerWithDefaultPrettyPrinter().writeValueAsString(next) : current;
    }

    private static ObjectNode object(ObjectMapper mapper, String json) throws IOException {
        JsonNode node = mapper.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(json);
        if (!(node instanceof ObjectNode)) throw new IOException("配置文件不是有效对象");
        return (ObjectNode) node;
    }

    private static boolean copyMissing(ObjectNode old, ObjectNode next) {
        boolean changed = false;
        java.util.Iterator<String> keys = old.fieldNames();
        while (keys.hasNext()) {
            String key = keys.next();
            if (!next.has(key)) {
                next.set(key, old.get(key));
                changed = true;
            }
        }
        return changed;
    }
}
