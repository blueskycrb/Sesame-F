package io.github.daqinshihuang.sesame.model.base;

import org.json.JSONObject;

import java.net.URLDecoder;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.daqinshihuang.sesame.model.normal.base.BaseModel;
import io.github.daqinshihuang.sesame.model.task.antGame.TaskAlternative;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.StringUtil;

/**
 * GR1.9 游戏小程序 / 第三方跳转任务的精简移植。
 *
 * <p>只在「任务已进黑名单」的分支调用：不改变原有任务完成逻辑，黑名单任务如果
 * 带跳转链接，才尝试用游戏中心/淘宝 life 接口补做。每个任务每天默认可执行 1 次。
 */
public final class GameTaskCompleter {

    private static final String TAG = "GameTask";
    private static final String CH_INFO = "chInfo_ch_appcenter__chsub_9patch";
    private static final String DEFAULT_SCENE = "ANTFOREST";
    private static final String TAOBAO_REFERER = "https://market.m.taobao.com";
    private static final String TB_TTID = "10001@alipay_android_10.5.0";

    private GameTaskCompleter() {
    }

    /** 黑名单分支调用；返回 true 表示本任务已接管（无论执行成功与否）。 */
    public static boolean handle(String listTitle, String title, String desc, String url, String bizKey) {
        String name = title + (StringUtil.isEmpty(desc) ? "" : "[" + desc + "]");
        if (StringUtil.isEmpty(url) && knownAppId(title).isEmpty()) {
            return false;
        }
        // 补做请求统一走闸门：循环里多条黑名单任务共用一个轮次，60 秒无请求自动开新一轮
        GameTaskCompleterRequestGate.beginRoundIfIdle();
        if (GameTaskCompleterRequestGate.isStopped()) {
            Log.i("游戏任务⏭️[" + name + "]#请求闸门已熔断，跳过补做（"
                    + GameTaskCompleterRequestGate.stopDetail() + "）");
            return true;
        }
        try {
            if (BaseModel.isMiniGameTaskDisallowed(title, desc, listTitle)) {
                Log.i("游戏任务⏭️跳过[" + name + "]#已加入不执行黑名单");
                return true;
            }
            // 与 TaskAlternative 同一套过滤：充值、到店付款、捐赠等交易履约/真实行为类任务，
            // 游戏中心模拟根本不可能完成，只会白打 4 个接口并加剧服务端限流
            if (TaskAlternative.isTransactionTask(bizKey) || TaskAlternative.isRealBehaviorTask(title, desc)) {
                Log.i("游戏任务⏭️跳过[" + name + "]#交易/履约或真实行为类，不模拟");
                return true;
            }
            boolean third = isThirdParty(url);
            String appId = urlParam(url, "appId");
            if (appId.isEmpty()) {
                appId = knownAppId(title);
            }
            boolean game = !third && !appId.isEmpty() && !url.contains("VISIT_FLOAT_BALL");
            if (!third && !game) {
                return false;
            }
            // 配额与 TaskAlternative 共用同一份（按账号持久化到 status.json）：
            // 原先这里另有一套内存计数，重启即清零，同一任务一天会被两条路径各模拟一次
            if (!TaskAlternative.hasExecuteQuota(listTitle, title, desc)) {
                return true;
            }
            boolean done = third ? completeThirdParty(name, url) : completeGame(name, appId, url);
            if (done) {
                TaskAlternative.recordExecuteQuota(listTitle, title, desc);
            }
            return true;
        } catch (Throwable t) {
            Log.i(TAG, "handle err[" + name + "]: " + t.getMessage());
            return true;
        }
    }

    /** 云端任务可能没有 targetUrl；这两个游戏用真机抓到的 appId 兜底。 */
    private static String knownAppId(String title) {
        if (title == null) {
            return "";
        }
        if (title.contains("梦幻消除战")) {
            return "2021005155672857";
        }
        if (title.contains("龙迹之城")) {
            return "2060170000380982";
        }
        return "";
    }

    private static boolean completeGame(String name, String appId, String url) {
        try {
            String chInfo = first(urlParam(url, "chInfo"), CH_INFO);
            String scene = first(urlParam(url, "scene"), DEFAULT_SCENE);
            JSONObject query = new JSONObject();
            query.put("appId", appId);
            query.put("chInfo", chInfo);
            query.put("reqType", "START_APP_FIRST_REQ");
            query.put("scene", scene);
            query.put("closeAd", false);
            String component = request("com.alipay.gamecenteruprod.biz.rpc.queryGameComponent", "[" + query + "]");
            if (GameTaskCompleterRequestGate.isStopped()) {
                return false;
            }

            JSONObject enter = new JSONObject();
            enter.put("actionCode", "enterGame");
            enter.put("gameId", appId);
            enter.put("paladinxVersion", "10.5.0");
            enter.put("source", "gameFramework");
            String enterResp = request("com.alipay.gamecenteruprod.biz.rpc.v3.submitUserAction", "[" + enter + "]");
            if (GameTaskCompleterRequestGate.isStopped()) {
                return false;
            }

            JSONObject attr = new JSONObject();
            attr.put("ALIVE_ENTER", "0");
            attr.put("CH_INFO", chInfo);
            attr.put("CPS_ID", "unknown");
            attr.put("PALADINX_VERSION", "10.5.0");
            attr.put("PLAY_SCENE", "NORMAL");
            attr.put("SCENE_ID", scene);
            JSONObject event = new JSONObject();
            event.put("appId", appId);
            event.put("eventAttrMap", attr);
            event.put("eventId", "GAME_FIRST_FRAME");
            event.put("idempotentNo", "platform_" + System.currentTimeMillis() + "_" + (int) (Math.random() * 100000) + "_0");
            event.put("source", "paladinx_auto");
            String eventResp = request("com.alipay.gameevent.biz.rpc.submitEvent", "[" + event + "]");
            if (GameTaskCompleterRequestGate.isStopped()) {
                return false;
            }
            // GR2 静态游戏表 + 厂商行为上报：表里有的游戏才按厂商协议上报进度
            boolean vendorSupported = io.github.daqinshihuang.sesame.model.task.antGame
                    .MiniGameVendorReporter.supports(appId);
            boolean vendorOk = false;
            if (vendorSupported) {
                java.util.List<String> actions = io.github.daqinshihuang.sesame.model.task.antGame
                        .MiniGameVendorReporter.resolveActions(appId, name);
                for (String action : actions) {
                    if (GameTaskCompleterRequestGate.isStopped()) {
                        break;
                    }
                    vendorOk |= io.github.daqinshihuang.sesame.model.task.antGame
                            .MiniGameVendorReporter.report(appId, name, "", action, 1, "GameTask");
                }
            }
            String durationResp = request("com.alipay.gamecenteruprod.biz.rpc.v3.submitUserPlayDurationAction",
                    "[{\"gameAppId\":\"" + appId + "\",\"playTime\":60,\"source\":\"" + chInfo + "\",\"statisticTag\":\"\"}]");
            // 只有游戏中心确实接住了才算「已执行」：空响应或明确失败时不占当日配额，
            // 否则每日 1 次的额度会被一次失败用掉，当天再没有重试机会，
            // 日志还会让人误以为已经做过
            boolean accepted = isSuccess(component) || isSuccess(eventResp);
            Log.farm("游戏任务▶️[" + name + "]#进入游戏中心 appId=" + appId
                    + " component=" + brief(component) + " event=" + brief(eventResp)
                    + " duration=" + brief(durationResp)
                    + " 厂商=" + (vendorSupported ? "已上报(" + vendorOk + ")" : "无适配")
                    + (accepted ? "" : " 结果=未被接受，本次不占当日次数"));
            return accepted;
        } catch (Throwable t) {
            Log.i(TAG, "completeGame err: " + t.getMessage());
            return false;
        }
    }

    private static boolean completeThirdParty(String name, String url) {
        try {
            String token = deep(url, "userToken");
            if (token.isEmpty()) token = deep(url, "third_token");
            if (token.isEmpty()) token = deep(url, "token");
            String scene = deep(url, "iepTaskSceneCode");
            if (scene.isEmpty()) scene = deep(url, "sceneCode");
            String taskType = deep(url, "iepTaskType");
            if (taskType.isEmpty()) taskType = deep(url, "taskType");
            if (token.isEmpty() || scene.isEmpty() || taskType.isEmpty()) {
                Log.i("跳转任务⏭️[" + name + "]#链接缺少 token/sceneCode/taskType");
                return false;
            }
            JSONObject biz = new JSONObject();
            biz.put("source", "taobao");
            biz.put("token", token);
            biz.put("taskType", taskType);
            biz.put("sceneCode", scene);
            JSONObject data = new JSONObject();
            data.put("bizType", "achievement.antFinishTask");
            data.put("bizParam", biz.toString());
            data.put("ttid", TB_TTID);
            String resp = request("mtop.aplatform.taobaolife.get", data.toString());
            Log.farm("跳转任务↗️[" + name + "]#" + brief(resp));
            if (GameTaskCompleterRequestGate.isStopped() || resp.isEmpty()) {
                return false;
            }
            return true;
        } catch (Throwable t) {
            Log.i(TAG, "completeThirdParty err: " + t.getMessage());
            return false;
        }
    }

    /** 游戏中心回包是否明确成功：空响应、非 JSON、success 缺失或为 false 都视为未成功 */
    private static boolean isSuccess(String resp) {
        if (resp == null || resp.isEmpty()) {
            return false;
        }
        try {
            return new JSONObject(resp).optBoolean("success", false);
        } catch (Exception e) {
            return false;
        }
    }

    /** 唯一请求入口：统一闸门（预算/节拍/熔断/结果分级），拒绝或异常返回空串。 */
    private static String request(String api, String data) {
        return GameTaskCompleterRpcCall.call(api, data);
    }

    private static boolean isThirdParty(String url) {
        return url.contains("jumpAction=") || url.contains("wakeup-transit")
                || url.contains("market.m.taobao.com") || url.contains("external_task_param=")
                || !deep(url, "userToken").isEmpty() || !deep(url, "tToken").isEmpty();
    }

    private static String deep(String url, String key) {
        String v = urlParam(url, key);
        if (!v.isEmpty()) return v;
        String nested = urlParam(url, "targetUrl");
        if (nested.isEmpty()) nested = urlParam(url, "url");
        if (nested.isEmpty()) return "";
        String decoded;
        try {
            decoded = URLDecoder.decode(nested, "UTF-8");
        } catch (Throwable t) {
            decoded = nested;
        }
        return urlParam(decoded, key);
    }

    private static String urlParam(String url, String key) {
        if (url == null) return "";
        Matcher m = Pattern.compile("[?&]" + Pattern.quote(key) + "=([^&#]*)").matcher(url);
        if (!m.find()) return "";
        try {
            return URLDecoder.decode(m.group(1), "UTF-8");
        } catch (Throwable t) {
            return m.group(1);
        }
    }

    private static String first(String a, String b) {
        return a == null || a.isEmpty() ? b : a;
    }

    private static String brief(String s) {
        if (s == null) return "";
        return s.length() > 180 ? s.substring(0, 180) + "..." : s;
    }
}
