/*
 * ===== Sesame-F 能力融合 =====
 * 本文件移植自上游：Xu (Sure-Xu)
 * 原包名：见对应上游仓库（已隔离）
 * 现包名：io.github.daqinshihuang.sesame
 * 说明：保留上游版权与原有能力，仅统一包名、导入与兼容接口。
 */
package io.github.daqinshihuang.sesame.model.task.antGame;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class SnifferRegistry {
    private static final Map<String, IGameSniffer> sniffers = new LinkedHashMap<>();

    /** quickExtract 的正则缓存：每次抓包都会调用，不能每次 Pattern.compile。 */
    private static final Map<String, Pattern> QUICK_PATTERNS = new ConcurrentHashMap<>();

    private static final SnifferRegistry INSTANCE = new SnifferRegistry();

    private SnifferRegistry() {
        register(DglsSniffer.INSTANCE);
        register(XjskpSniffer.INSTANCE);
        register(HnycSniffer.INSTANCE);
        register(LmctSniffer.INSTANCE);
        register(ZgwhxSniffer.INSTANCE);
    }

    public static SnifferRegistry getInstance() {
        return INSTANCE;
    }

    private void register(IGameSniffer sniffer) {
        sniffers.put(sniffer.getAppId(), sniffer);
    }

    public String detectEnvironment(Map<String, String> params, String url, Map<String, String> headers) {
        // 抓包入口的 params/headers 可能为 null（无 query、无 header 的请求），空安全避免整条链路断掉
        String joined = params == null ? "" : String.join(",", params.values());
        String referer = "";
        if (headers != null) {
            for (Map.Entry<String, String> entry : headers.entrySet()) {
                if (entry.getKey() != null && "referer".equalsIgnoreCase(entry.getKey())
                        && entry.getValue() != null) {
                    referer = entry.getValue();
                    break;
                }
            }
        }
        String lowerCase = (joined + (url == null ? "" : url) + referer).toLowerCase(Locale.ROOT);
        if (lowerCase.contains("senlin") || lowerCase.contains("mayisenlin")) {
            return "AntForest";
        }
        if (lowerCase.contains("zhuangyuan") || lowerCase.contains("antfarm")) {
            return "AntFarm";
        }
        return (lowerCase.contains("haiyang") || lowerCase.contains("ocean")) ? "AntOcean" : "GameCenter";
    }

    public IGameSniffer getSniffer(String appId) {
        return sniffers.get(appId);
    }

    public String quickExtract(String key, String source) {
        if (key == null || key.isEmpty() || source == null) {
            return null;
        }
        Pattern pattern = QUICK_PATTERNS.get(key);
        if (pattern == null) {
            pattern = Pattern.compile("(?i)(?:" + key + ")[\"=:\\s]*([^&\" \n]+)");
            Pattern old = QUICK_PATTERNS.putIfAbsent(key, pattern);
            if (old != null) {
                pattern = old;
            }
        }
        Matcher matcher = pattern.matcher(source);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return null;
    }
}
