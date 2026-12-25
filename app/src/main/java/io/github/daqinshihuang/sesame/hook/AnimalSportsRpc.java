package io.github.daqinshihuang.sesame.hook;

import org.json.JSONArray;
import org.json.JSONObject;

import io.github.daqinshihuang.sesame.model.task.antAnimalGuess.AnimalGuessRequestGate;
import io.github.daqinshihuang.sesame.mtop.bridge.MtopCaller;
import io.github.daqinshihuang.sesame.util.Log;

/**
 * 动物运动会（支付宝彩票频道 zoo-game-alipay）的 MTOP 直调。
 *
 * <p>这个活动不是第三方私服，是支付宝自己的 H5：{@code caipiao.m.taobao.com/app/zoo-game-alipay}，
 * 所有接口都在 mtop 上，走宿主登录态即可，不需要外部域名、也不需要手填 token。
 *
 * <p>接口与参数来自该页面的前端 bundle（g.alicdn.com/caipiao/zoo-game-alipay/…/main/index.js）与真机 trace：
 * <ul>
 *   <li>{@code getConfigData} → data.accessCode，后续接口都要带它；</li>
 *   <li>{@code getUserAmount} / {@code getInfo} → 积分余额、当前期号；</li>
 *   <li>{@code getUserMultiTaskListByScene} → 任务列表（含 userTaskId）；</li>
 *   <li>{@code rewardWithTaskRewardInfo} → 领取任务奖励。</li>
 * </ul>
 */
public final class AnimalSportsRpc {

    private static final String TAG = "AnimalSportsRpc";

    /** 动物运动会小程序 appId（授权码要用它） */
    public static final String APP_ID = "2021002175686098";

    private static final String VERSION = "1.0";
    private static final String REFERER = "https://caipiao.m.taobao.com/app/zoo-game-alipay/main/index.html";

    public static final String API_CONFIG = "mtop.agtech.alicp.config.data.getConfigData";
    public static final String API_AMOUNT = "mtop.alicpbingo.AlicpRaceService.getUserAmount";
    public static final String API_INFO = "mtop.alicpbingo.AlicpRaceService.getInfo";
    public static final String API_TASKS = "mtop.alicp.task.platform.getUserMultiTaskListByScene";
    public static final String API_REWARD = "mtop.alicp.task.platform.rewardWithTaskRewardInfo";
    public static final String API_ORDER = "mtop.alicpbingo.AlicpRaceService.createOrder";

    /** 活动任务场景码（前端 getAppConfig 下发，抓包里固定这个值） */
    private static final String SCENE_CODE = "dwxqcng_alipay_task";

    private AnimalSportsRpc() {
    }

    public static JSONObject call(String api, JSONObject data) {
        // 统一闸门：每日预算、最小间隔、同 key 尝试上限与连续失败熔断。
        if (!AnimalGuessRequestGate.allow("animalguess|" + api)) {
            Log.record(TAG + " " + api + " 预算/节拍/熔断跳过");
            return null;
        }
        try {
            JSONObject headers = buildHeaders();
            // 动物运动会只使用支付宝宿主 MTOP 登录态。额外携带芝麻粒保存的 alty_sso_token
            // 会让 getUserAmount 返回 EXPIRED_TOKEN，积分读取失败后自动下注也被一并跳过。
            // F 侧无 MtopUtil/LeiYouJiRpc：复用 MtopCaller(宿主 MtopService.syncRequestFastJson) 直调，
            // wua/asac 由宿主 mtopsdk 按 needWua=false 自行处理，与上游 MtopUtil 同源。
            String resp = MtopCaller.call(ApplicationHook.getClassLoader(), api, VERSION,
                    data == null ? "{}" : data.toString(), headers.toString(), true, false, 15000);
            if (resp == null || resp.isEmpty()) {
                Log.record(TAG + " " + api + " 无响应");
                AnimalGuessRequestGate.recordFailure();
                AnimalGuessRequestGate.sleep();
                return null;
            }
            AnimalGuessRequestGate.record(resp);
            AnimalGuessRequestGate.sleep();
            return new JSONObject(resp);
        } catch (Throwable t) {
            Log.err(TAG, api + " 调用异常:", t);
            AnimalGuessRequestGate.recordFailure();
            AnimalGuessRequestGate.sleep();
            return null;
        }
    }

    static JSONObject buildHeaders() throws org.json.JSONException {
        JSONObject headers = new JSONObject();
        headers.put("alty_ext", "version=2");
        headers.put("Referer", REFERER);
        return headers;
    }

    /** ret 里含 SUCCESS 即视为调用成功 */
    public static boolean isOk(JSONObject result) {
        if (result == null) {
            return false;
        }
        JSONArray ret = result.optJSONArray("ret");
        if (ret == null) {
            return false;
        }
        for (int i = 0; i < ret.length(); i++) {
            if (String.valueOf(ret.optString(i, "")).contains("SUCCESS")) {
                return true;
            }
        }
        return false;
    }

    public static String retText(JSONObject result) {
        if (result == null) {
            return "无响应";
        }
        JSONArray ret = result.optJSONArray("ret");
        return ret == null ? "无 ret 字段" : ret.optString(0, "?");
    }

    public static JSONObject data(JSONObject result) {
        return result == null ? null : result.optJSONObject("data");
    }

    // ═══════════════════════════ 业务接口 ═══════════════════════════

    /** 活动配置：返回体里的 accessCode 是后续接口必须带的会话标识。 */
    public static JSONObject config() {
        try {
            JSONObject req = new JSONObject();
            req.put("config", "zoo-game-alipay");
            return call(API_CONFIG, req);
        } catch (Throwable t) {
            Log.err(TAG, "config err:", t);
            return null;
        }
    }

    /** 积分余额：data.result */
    public static JSONObject userAmount(String accessCode, String authCode) {
        try {
            JSONObject req = new JSONObject();
            req.put("accessCode", accessCode == null ? "" : accessCode);
            req.put("authCode", authCode == null ? "" : authCode);
            return call(API_AMOUNT, req);
        } catch (Throwable t) {
            Log.err(TAG, "userAmount err:", t);
            return null;
        }
    }

    /** 当前期号 / 下注项 / 截止时间 */
    public static JSONObject info(String accessToken, String authCode) {
        try {
            JSONObject req = new JSONObject();
            req.put("accessToken", accessToken == null ? "" : accessToken);
            req.put("authCode", authCode == null ? "" : authCode);
            return call(API_INFO, req);
        } catch (Throwable t) {
            Log.err(TAG, "info err:", t);
            return null;
        }
    }

    /** 任务列表：userGroupTaskList 里带 userTaskId / status / rewardStatus */
    public static JSONObject taskList() {
        try {
            JSONObject req = new JSONObject();
            req.put("bizId", 1);
            req.put("sceneCode", SCENE_CODE);
            return call(API_TASKS, req);
        } catch (Throwable t) {
            Log.err(TAG, "taskList err:", t);
            return null;
        }
    }

    /** 领取单个任务奖励 */
    public static JSONObject reward(String userTaskId, String source) {
        try {
            JSONObject req = new JSONObject();
            req.put("bizId", 1);
            req.put("userTaskId", userTaskId);
            req.put("source", source == null || source.isEmpty() ? "1" : source);
            return call(API_REWARD, req);
        } catch (Throwable t) {
            Log.err(TAG, "reward err:", t);
            return null;
        }
    }

    /**
     * 下注（猜冠军）。
     *
     * <p>{@code betNumber} 的格式来自页面 bundle 里的 {@code X(betItem, chipValue, n)}：
     * {@code [注数, 选项字母, 每注积分].join(":")}，多个选项用 {@code _} 连接，例如 {@code "3:A:20"}。
     * 注意服务端每期只接受一次下单，重复下单会返回 CREATEORDER_UPFEENUM_OF_ISSUE_ERROR。
     */
    public static JSONObject createOrder(long issueId, String betNumber, String accessToken, String authCode) {
        try {
            JSONObject req = new JSONObject();
            req.put("issueId", issueId);
            req.put("betNumber", betNumber);
            req.put("usePointCard", false);
            // 页面中间件会给非 getUserAmount 的接口自动补 accessToken（值为活动下发的 accessCode），
            // 我们自己直调没有这层中间件，必须显式带上，否则服务端报 FAIL_SYS_BIZPARAM_MISSED。
            if (accessToken != null && !accessToken.isEmpty()) {
                req.put("accessToken", accessToken);
            }
            if (authCode != null && !authCode.isEmpty()) {
                req.put("authCode", authCode);
            }
            return call(API_ORDER, req);
        } catch (Throwable t) {
            Log.err(TAG, "createOrder err:", t);
            return null;
        }
    }
}