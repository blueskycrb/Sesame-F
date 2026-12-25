package io.github.daqinshihuang.sesame.data;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** 从最新磁盘内容开始合并，未编辑的字段和外部版本的元数据原样保留。 */
final class SharedSettings {
    private SharedSettings() {}

    private static ObjectNode read(ObjectMapper mapper, String json) throws IOException {
        JsonNode node = mapper.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(json);
        if (!(node instanceof ObjectNode)) throw new IOException("共享配置格式不正确");
        return (ObjectNode) node;
    }

    private static ObjectNode child(ObjectNode parent, String name) throws IOException {
        if (!parent.has(name)) return parent.putObject(name);
        if (!parent.path(name).isObject()) throw new IOException("配置结构不兼容");
        return (ObjectNode) parent.get(name);
    }

    static String patchTasks(ObjectMapper mapper, String disk, Map<String,Object> changes) throws IOException {
        ObjectNode root = disk == null ? mapper.createObjectNode() : read(mapper, disk);
        ObjectNode groups = child(root, "modelFieldsMap");
        for (Map.Entry<String,Object> entry : changes.entrySet()) {
            String key = entry.getKey();
            int split = key.indexOf('|');
            if (split <= 0 || split == key.length() - 1) throw new IOException("配置键格式不正确");
            ObjectNode group = child(groups, key.substring(0, split));
            child(group, key.substring(split + 1)).set("value", mapper.valueToTree(entry.getValue()));
        }
        return mapper.writerWithDefaultPrettyPrinter().writeValueAsString(root);
    }

    static String patchApp(ObjectMapper mapper, String disk, String baseline, String edited) throws IOException {
        ObjectNode output = read(mapper, disk);
        apply(output, read(mapper, baseline), read(mapper, edited));
        return mapper.writerWithDefaultPrettyPrinter().writeValueAsString(output);
    }

    private static void apply(ObjectNode output, ObjectNode before, ObjectNode after) {
        Set<String> keys = new HashSet<>();
        before.fieldNames().forEachRemaining(keys::add);
        after.fieldNames().forEachRemaining(keys::add);
        for (String key : keys) {
            JsonNode a = before.get(key), b = after.get(key);
            if (Objects.equals(a, b)) continue;
            if (b == null) output.remove(key);
            else if (a instanceof ObjectNode && b instanceof ObjectNode && output.get(key) instanceof ObjectNode)
                apply((ObjectNode) output.get(key), (ObjectNode) a, (ObjectNode) b);
            else output.set(key, b);
        }
    }
}
