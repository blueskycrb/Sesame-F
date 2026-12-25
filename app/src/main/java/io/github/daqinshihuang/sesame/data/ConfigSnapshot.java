package io.github.daqinshihuang.sesame.data;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;

/** 先在独立对象上验证完整输入，再更新共享实例，保留旧版本未提供的字段。 */
final class ConfigSnapshot {
    private ConfigSnapshot() {}

    static void apply(ObjectMapper mapper, String json, Object target) throws IOException {
        if (json == null || !json.trim().startsWith("{")) {
            throw new IOException("配置为空或不是 JSON 对象");
        }
        mapper.readerFor(target.getClass())
                .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readValue(json);
        mapper.readerForUpdating(target).readValue(json);
    }
}
