package io.github.daqinshihuang.sesame.model.task.antOrchard;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;

import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.mtop.bridge.MtopCaller;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.MessageUtil;
import io.github.daqinshihuang.sesame.util.Status;

/**
 * 芭芭农场「小队亲密度礼包」领取：亲密度 50 / 100 / 150 三档合计 2000g 肥料。
 * <p>请求走淘宝 H5 通道；6 点前不动作（凌晨队伍尚未重算完整），领取成功后当天不再查。
 */
public final class OrchardTeamIntimacy {

    private static final String TAG = "OrchardTeamIntimacy";

    private static final String API_TEAM_INFO = "mtop.tmall.farm.orchard.team.getTeamTaskInfo";
    private static final String API_TEAM_REWARD = "mtop.tmall.farm.orchard.team.rewardTeamIntimacy";

    private static final String VERSION = "20260721.01";
    private static final String SOURCE = "ch_appcenter__chsub_9patch";
    private static final String TTID = "1568860058617@taobao_android_10.62.10";
    private static final String REFERER = "https://pages-fast.m.taobao.com/wow/z/hdwk/farm-ssr/tmfarm";

    private static final String FLAG_INTIMACY = "orchardTeamIntimacy::claim";
    private static final String FLAG_ROLE_CAPTAIN = "orchardTeamRole::captain";
    private static final String FLAG_ROLE_MEMBER = "orchardTeamRole::member";

    private static final String SCENE_FUGUO = "FUGUO";
    private static final String SCENE_ORCHARD = "ORCHARD";
    private static volatile String preferredScene = SCENE_FUGUO;
    private static volatile boolean preferredPost = false;

    private static final int CLAIM_FROM_HOUR = 6;
    private static final int MAX_ROUNDS = 5;

    private OrchardTeamIntimacy() {
    }

    /** 角色缓存 tag（按账号隔离），队伍查询与换种/让路判定共用同一拼法 */
    public static String roleTag(boolean captain, String userId) {
        return (captain ? FLAG_ROLE_CAPTAIN : FLAG_ROLE_MEMBER)
                + (userId == null || userId.isEmpty() ? "" : "_" + userId);
    }

    private static String body(String scene) {
        return "{\"plantMode\":\"team\",\"requestType\":\"NORMAL\",\"sceneCode\":\"" + scene
                + "\",\"source\":\"" + SOURCE + "\",\"version\":\"" + VERSION + "\"}";
    }

    private static JSONObject call(String api, String scene, boolean post) {
        if (!OrchardRequestGate.allow(AntOrchardRpcCall.requestKey(api, scene),
                MemberActionBudget.CAT_ORCHARD_FRIEND)) {
            return null;
        }
        try {
            String raw = MtopCaller.call(ApplicationHook.getClassLoader(), api, "1.0", body(scene),
                    "{\"referer\":\"" + REFERER + "\"}", TTID, post, true, 15000);
            OrchardRequestGate.record(raw);
            OrchardRequestGate.sleep();
            if (raw == null || raw.isEmpty()) {
                return null;
            }
            return new JSONObject(raw);
        } catch (Throwable t) {
            OrchardRequestGate.recordFailure();
            Log.i(TAG, "call err api=" + api + " scene=" + scene + " post=" + post + ": " + t);
            OrchardRequestGate.sleep();
            return null;
        }
    }

    private static boolean ok(JSONObject jo) {
        try {
            return Boolean.TRUE.equals(MessageUtil.checkResultCode(TAG, jo));
        } catch (Throwable t) {
            return false;
        }
    }

    private static String retOf(JSONObject jo) {
        JSONArray ret = jo == null ? null : jo.optJSONArray("ret");
        if (ret == null || ret.length() == 0) {
            return "无ret";
        }
        return ret.optString(0, "?");
    }

    private static JSONObject queryTeamInfo() {
        JSONObject first = call(API_TEAM_INFO, preferredScene, preferredPost);
        if (first == null || ok(first)) {
            return first;
        }
        if (!retOf(first).contains("NotInTeamPlantError")) {
            return first;
        }
        for (String scene : new String[]{SCENE_FUGUO, SCENE_ORCHARD}) {
            if (OrchardRequestGate.isStopped()) {
                break;
            }
            for (boolean post : new boolean[]{false, true}) {
                if (OrchardRequestGate.isStopped()) {
                    break;
                }
                if (scene.equals(preferredScene) && post == preferredPost) {
                    continue;
                }
                JSONObject jo = call(API_TEAM_INFO, scene, post);
                if (jo != null && ok(jo)) {
                    preferredScene = scene;
                    preferredPost = post;
                    Log.farm("芭芭农场👥亲密度[查询成功][" + scene + (post ? "/POST" : "/GET") + "]");
                    return jo;
                }
            }
        }
        return first;
    }

    private static int countCanReward(JSONArray rewardList) {
        if (rewardList == null || rewardList.length() == 0) {
            return 0;
        }
        int n = 0;
        for (int i = 0; i < rewardList.length(); i++) {
            if (OrchardRequestGate.isStopped()) {
                break;
            }
            JSONObject r = rewardList.optJSONObject(i);
            if (r != null && r.optBoolean("canReward", false) && !r.optBoolean("hasRewarded", true)) {
                n++;
            }
        }
        return n;
    }

    /**
     * 领取三档亲密度礼包。6 点前直接返回，不发任何请求。
     */
    public static void claim(String userId) {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (hour < CLAIM_FROM_HOUR) {
            return;
        }
        if (Status.hasFlagToday(FLAG_INTIMACY)) {
            return;
        }
        try {
            JSONObject info = queryTeamInfo();
            String ret = info == null ? "" : retOf(info);
            if (info == null) {
                return;
            }
            if (!ok(info)) {
                if (ret.contains("NotInTeamPlantError")) {
                    Log.farm("芭芭农场👥亲密度[非合种队伍][跳过]");
                    Status.flagToday(FLAG_INTIMACY, userId);
                } else {
                    Log.farm("芭芭农场⚠️亲密度[队伍查询失败" + ret + "]");
                }
                return;
            }
            JSONObject data = info.optJSONObject("data");
            if (data == null) {
                Status.flagToday(FLAG_INTIMACY, userId);
                return;
            }
            if (data.has("captain")) {
                boolean isCaptain = data.optBoolean("captain", false);
                Status.clearFlag(roleTag(!isCaptain, userId));
                Status.flagToday(roleTag(isCaptain, userId));
            }
            if (!data.optBoolean("enableIntimacy", false)) {
                Log.farm("芭芭农场👥亲密度[队伍未开启]");
                Status.flagToday(FLAG_INTIMACY, userId);
                return;
            }
            int intimacy = data.optInt("intimacy", -1);
            int maxIntimacy = data.optInt("maxIntimacy", -1);
            int remain = data.optInt("totalTeamCanRewardAmount", 0);
            int pending = countCanReward(data.optJSONArray("rewardList"));
            if (pending <= 0 || remain <= 0) {
                Log.farm("芭芭农场👥亲密度[今日无可领][" + intimacy + "/" + maxIntimacy + "]");
                Status.flagToday(FLAG_INTIMACY, userId);
                return;
            }

            int gained = 0;
            int rounds = 0;
            int left = remain;
            while (rounds < MAX_ROUNDS && left > 0) {
                if (OrchardRequestGate.isStopped()) {
                    break;
                }
                rounds++;
                JSONObject resp = call(API_TEAM_REWARD, preferredScene, preferredPost);
                if (resp == null) {
                    Log.farm("芭芭农场👥亲密度[领取无返回][已领" + gained + "g][下轮重试]");
                    if (gained > 0) {
                        Status.flagToday(FLAG_INTIMACY, userId);
                    }
                    return;
                }
                if (!ok(resp)) {
                    Log.farm("芭芭农场⚠️亲密度[领取失败" + retOf(resp) + "][已领" + gained + "g]");
                    if (gained > 0) {
                        Status.flagToday(FLAG_INTIMACY, userId);
                    }
                    return;
                }
                JSONObject after = call(API_TEAM_INFO, preferredScene, preferredPost);
                JSONObject afterData = after == null ? null : after.optJSONObject("data");
                if (afterData == null) {
                    Log.farm("芭芭农场👥亲密度[已发请求][额度未核对][停止]");
                    break;
                }
                int newLeft = afterData.optInt("totalTeamCanRewardAmount", left);
                if (newLeft >= left) {
                    Log.farm("芭芭农场👥亲密度[额度未变" + left + "g][停止重试]");
                    break;
                }
                gained += left - newLeft;
                left = newLeft;
                if (countCanReward(afterData.optJSONArray("rewardList")) <= 0) {
                    break;
                }
            }

            if (gained > 0) {
                Log.farm("芭芭农场👥亲密度[领取" + gained + "g][亲密度" + intimacy + "/" + maxIntimacy
                        + "][剩余" + left + "g]");
                Status.flagToday(FLAG_INTIMACY, userId);
            } else if (left <= 0) {
                Status.flagToday(FLAG_INTIMACY, userId);
            } else {
                Log.farm("芭芭农场👥亲密度[未领到][剩余" + left + "g][下轮重试]");
            }
        } catch (Throwable t) {
            Log.i(TAG, "claim err: " + t);
        }
    }
}