package io.github.daqinshihuang.sesame.ui;

import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

public final class ConfigPushDiff {
    private ConfigPushDiff() {}

    public static boolean allowed(String path) {
        return "config_v2.json".equals(path) || "global_config_v2.json".equals(path)
                || "appConfig.json".equals(path) || "config_common.json".equals(path)
                || "token_config.json".equals(path)
                || (path != null && path.matches("config/[0-9A-Za-z_-]+/config_v2[.]json"));
    }

    // 只保留已确认内容的指纹，不缓存配置或凭证原文。
    static Map<String,String> changed(JSONObject files, Map<String,String> confirmed) throws Exception {
        Map<String,String> changes = new HashMap<>();
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        List<String> skip = new ArrayList<>();
        for (Iterator<String> it = files.keys(); it.hasNext();) {
            String path = it.next();
            String text = files.getString(path);
            if (!allowed(path) || text.trim().isEmpty()) {
                skip.add(path);
                continue;
            }
            String hash = Arrays.toString(digest.digest(text.getBytes(StandardCharsets.UTF_8)));
            if (hash.equals(confirmed.get(path))) skip.add(path);
            else changes.put(path, hash);
        }
        for (String path : skip) files.remove(path);
        return changes;
    }
}
