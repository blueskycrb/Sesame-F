package io.github.daqinshihuang.sesame.model.normal.answerAI;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;

/** 自定义 AI 的地址解析和协议转换。仅按用户填写的地址发请求。 */
final class OpenAiRelay {
    final HttpUrl url;
    final boolean local;
    private final boolean responses;

    private OpenAiRelay(HttpUrl url, boolean local, boolean responses) {
        this.url = url;
        this.local = local;
        this.responses = responses;
    }

    static OpenAiRelay parse(String raw, boolean responses) {
        if (raw == null || raw.trim().isEmpty()) return null;
        String address = raw.trim();
        boolean shorthand = !address.contains("://");
        HttpUrl base = HttpUrl.parse(shorthand ? "http://" + address : address);
        if (base == null || !base.username().isEmpty() || !base.password().isEmpty()) return null;
        boolean local = isLocal(base.host());
        if (shorthand && !local) return null;
        String path = base.encodedPath().replaceFirst("/+$", "");
        // 完整地址只保留服务前缀，切换协议时替换旧后缀，不重复拼接。
        if (local && path.isEmpty()) path = "/v1";
        path = path.replaceFirst("/(?:responses|chat/completions)$", "");
        path += responses ? "/responses" : "/chat/completions";
        return new OpenAiRelay(base.newBuilder().encodedPath(path).fragment(null).build(), local, responses);
    }

    private static boolean isLocal(String host) {
        if ("localhost".equals(host) || "::1".equals(host) || host.endsWith(".local")) return true;
        if (host.contains(":")) return host.matches("f[cd][0-9a-f]{2}:.*");
        String[] parts = host.split("\\.", -1);
        if (parts.length != 4) return false;
        for (String part : parts) {
            if (!part.matches("0|[1-9][0-9]{0,2}") || Integer.parseInt(part) > 255) return false;
        }
        int a = Integer.parseInt(parts[0]), b = Integer.parseInt(parts[1]);
        return a == 127 || a == 10 || (a == 192 && b == 168) || (a == 172 && b >= 16 && b <= 31);
    }

    Request request(String model, String text, String token, int limit) throws JSONException {
        JSONObject body = new JSONObject().put("model", model).put("stream", false);
        if (responses) {
            body.put("input", text);
        } else {
            body.put("messages", new JSONArray().put(new JSONObject().put("role", "user").put("content", text)));
        }
        if (limit > 0) body.put(responses ? "max_output_tokens" : "max_tokens", limit);
        Request.Builder builder = new Request.Builder().url(url)
                .post(RequestBody.create(body.toString(), MediaType.parse("application/json")));
        if (!token.isEmpty()) builder.header("Authorization", "Bearer " + token);
        return builder.build();
    }

    static String answer(String raw) throws JSONException {
        JSONObject json = new JSONObject(raw);
        String direct = text(json.opt("output_text"));
        if (!direct.isEmpty()) return direct;
        JSONArray output = json.optJSONArray("output");
        if (output != null) {
            StringBuilder result = new StringBuilder();
            for (int i = 0; i < output.length(); i++) {
                JSONObject item = output.optJSONObject(i);
                if (item == null || !"message".equals(item.optString("type", "message"))) continue;
                result.append(text(item.opt("content")));
            }
            return result.toString();
        }
        JSONArray choices = json.optJSONArray("choices");
        JSONObject first = choices == null ? null : choices.optJSONObject(0);
        if (first == null) return "";
        JSONObject message = first.optJSONObject("message");
        return text(message == null ? first.opt("text") : message.opt("content"));
    }

    private static String text(Object value) {
        if (value instanceof String) return (String) value;
        if (!(value instanceof JSONArray)) return "";
        JSONArray parts = (JSONArray) value;
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < parts.length(); i++) {
            JSONObject part = parts.optJSONObject(i);
            if (part == null) continue;
            String type = part.optString("type", "text");
            if (("text".equals(type) || "output_text".equals(type)) && part.opt("text") instanceof String) {
                result.append(part.optString("text"));
            }
        }
        return result.toString();
    }
}
