/*
 * ===== Sesame-F 能力融合 =====
 * 本文件移植自上游：Sesame-GR (Dragon813)
 * 原包名：见对应上游仓库（已隔离）
 * 现包名：io.github.daqinshihuang.sesame
 * 说明：保留上游版权与原有能力，仅统一包名、导入与兼容接口。
 */
package io.github.daqinshihuang.sesame.model.normal.answerAI;

import okhttp3.*;
import org.json.JSONArray;
import org.json.JSONObject;
import io.github.daqinshihuang.sesame.util.HttpClientProvider;
import io.github.daqinshihuang.sesame.util.Log;

import java.util.List;

import static io.github.daqinshihuang.sesame.util.JsonUtil.getValueByPath;

/**
 * GenAI帮助类
 *
 * @author Xiong
 */
public class GeminiAI implements AnswerAIInterface {
    private final String TAG = GeminiAI.class.getSimpleName();
    /** 全应用共用调度器与连接池，避免各 AI 客户端重复占用线程。 */
    private static final OkHttpClient CLIENT = HttpClientProvider.shared();

    private final String url = "https://api.genai.gd.edu.kg/google";

    private final String token;

    /** 最近一次请求的结果分级，供上层熔断/埋点读取。 */
    private volatile AnswerAIResultPolicy.Outcome lastOutcome = AnswerAIResultPolicy.Outcome.UNKNOWN;

    @Override
    public AnswerAIResultPolicy.Outcome lastOutcome() {
        return lastOutcome;
    }

    // 私有构造函数，防止外部实例化
    public GeminiAI(String token) {
        if (token != null && !token.isEmpty()) {
            this.token = token;
        } else {
            this.token = "";
        }
    }

    /**
     * 获取AI回答结果
     *
     * @param text 问题内容
     * @return AI回答结果
     */
    @Override
    public String getAnswerStr(String text) {
        Response response = null;
        String result = "";
        try {
            JSONObject part = new JSONObject().put("text", "只回答答案 " + text);
            JSONObject content = new JSONObject().put("parts", new JSONArray().put(part));
            JSONObject bodyObject = new JSONObject().put("contents", new JSONArray().put(content));
            OkHttpClient client = CLIENT;
            MediaType mediaType = MediaType.parse("application/json");
            RequestBody body = RequestBody.create(bodyObject.toString(), mediaType);
            String url2 = url + "/v1beta/models/gemini-1.5-flash:generateContent?key=" + token;
            Request request = new Request.Builder()
                    .url(url2)
                    .method("POST", body)
                    .addHeader("Content-Type", "application/json")
                    .build();
            response = client.newCall(request).execute();
            if (response.body() == null) {
                lastOutcome = AnswerAIResultPolicy.Outcome.EMPTY;
                return result;
            }
            String json = response.body().string();
            if (!response.isSuccessful()) {
                lastOutcome = AnswerAIResultPolicy.classifyHttp(response.code());
                Log.other("Gemini请求失败[" + response.code() + "/" + lastOutcome + "]："
                        + AnswerAIResultPolicy.safeLog(json, token, AnswerAIResultPolicy.DEFAULT_LOG_MAX_LENGTH));
                //可能key出错了
                return result;
            }
            JSONObject jsonObject = new JSONObject(json);
            result = getValueByPath(jsonObject, "candidates.[0].content.parts.[0].text");
            lastOutcome = result != null && !result.isEmpty()
                    ? AnswerAIResultPolicy.Outcome.SUCCESS : AnswerAIResultPolicy.Outcome.EMPTY;
        } catch (Throwable t) {
            lastOutcome = AnswerAIResultPolicy.classifyError(t);
            Log.printStackTrace(TAG, t);
        } finally {
            if (response != null) {
                response.close();
            }
        }
        return result;
    }

    /**
     * 获取答案
     *
     * @param title     问题
     * @param answerList 答案集合
     * @return 空没有获取到
     */
    @Override
    public Integer getAnswer(String title, List<String> answerList) {
        StringBuilder answerStr = new StringBuilder();
        for (String answer : answerList) {
            answerStr.append("[").append(answer).append("]");
        }
        String answerResult = getAnswerStr(title + "\n" + answerStr);
        // 原实现按顺序 contains：选项互为子串（「苹果」/「苹果醋」）时会抢先命中错误项，
        // 统一解析改为精确 → 唯一包含，多义时判定失败而不是瞎猜
        Integer index = AnswerAIResultPolicy.parseChoiceIndex(answerResult, answerList);
        if (index != null) {
            if (lastOutcome == AnswerAIResultPolicy.Outcome.UNKNOWN
                    || lastOutcome == AnswerAIResultPolicy.Outcome.EMPTY) {
                lastOutcome = AnswerAIResultPolicy.Outcome.SUCCESS;
            }
            return index;
        }
        if (answerResult != null && !answerResult.isEmpty()) {
            if (lastOutcome == AnswerAIResultPolicy.Outcome.SUCCESS) {
                lastOutcome = AnswerAIResultPolicy.Outcome.INVALID_INDEX;
            }
            Log.record("AI🧠回答，返回数据：" + AnswerAIResultPolicy.safeLog(answerResult, token,
                    AnswerAIResultPolicy.DEFAULT_LOG_MAX_LENGTH));
        }
        return -1;
    }
}
