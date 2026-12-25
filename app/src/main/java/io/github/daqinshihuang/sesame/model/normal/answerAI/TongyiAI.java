/*
 * ===== Sesame-F 能力融合 =====
 * 本文件移植自上游：Sesame-GR (Dragon813)
 * 原包名：见对应上游仓库（已隔离）
 * 现包名：io.github.daqinshihuang.sesame
 * 说明：保留上游版权与原有能力，仅统一包名、导入与兼容接口。
 */
package io.github.daqinshihuang.sesame.model.normal.answerAI;

import io.github.daqinshihuang.sesame.util.HttpClientProvider;
import io.github.daqinshihuang.sesame.util.JsonUtil;
import io.github.daqinshihuang.sesame.util.Log;
import okhttp3.*;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;


public class TongyiAI implements AnswerAIInterface {

    private final String TAG = TongyiAI.class.getSimpleName();
    /** 全应用共用调度器与连接池，避免各 AI 客户端重复占用线程。 */
    private static final OkHttpClient CLIENT = HttpClientProvider.shared();

    private final String url = "https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions";

    private final String token;

    /** 最近一次请求的结果分级，供上层熔断/埋点读取。 */
    private volatile AnswerAIResultPolicy.Outcome lastOutcome = AnswerAIResultPolicy.Outcome.UNKNOWN;

    @Override
    public AnswerAIResultPolicy.Outcome lastOutcome() {
        return lastOutcome;
    }

    public TongyiAI(String token) {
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
        String result = "";
        Response response = null;
        try {
            OkHttpClient client = CLIENT;
            JSONObject contentObject = new JSONObject();
            contentObject.put("role", "user");
            contentObject.put("content", text);
            JSONArray messageArray = new JSONArray();
            messageArray.put(contentObject);
            JSONObject bodyObject = new JSONObject();
            bodyObject.put("model", "qwen-turbo");
            bodyObject.put("messages", messageArray);
            String contentType = "application/json";
            RequestBody body = RequestBody.create(bodyObject.toString(), MediaType.parse(contentType));
            Request request = new Request.Builder()
                    .url(url)
                    .method("POST", body)
                    .addHeader("Authorization", "Bearer " + token)
                    .addHeader("Content-Type", contentType)
                    .build();
            response = client.newCall(request).execute();
            if (response.body() == null) {
                lastOutcome = AnswerAIResultPolicy.Outcome.EMPTY;
                return result;
            }
            String json = response.body().string();
            if (!response.isSuccessful()) {
                lastOutcome = AnswerAIResultPolicy.classifyHttp(response.code());
                Log.other("Tongyi请求失败[" + response.code() + "/" + lastOutcome + "]："
                        + AnswerAIResultPolicy.safeLog(json, token, AnswerAIResultPolicy.DEFAULT_LOG_MAX_LENGTH));
                return result;
            }
            JSONObject jsonObject = new JSONObject(json);
            result = JsonUtil.getValueByPath(jsonObject, "choices.[0].message.content");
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
        int size = answerList.size();
        StringBuilder answerStr = new StringBuilder();
        for (int i = 0; i < size; i++) {
            answerStr.append(i + 1).append(".[").append(answerList.get(i)).append("]\n");
        }
        String answerResult = getAnswerStr("问题：" + title + "\n\n" + "答案列表：\n\n" + answerStr + "\n\n" + "请只返回答案列表中的序号");
        // 通义常回「答案：2」「2.」这类带前缀的序号，直接 parseInt 会抛异常；
        // 统一解析按 JSON 数字 → 精确文本 → 字母序号 → 唯一包含 → 最后一个数字逐级降级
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
