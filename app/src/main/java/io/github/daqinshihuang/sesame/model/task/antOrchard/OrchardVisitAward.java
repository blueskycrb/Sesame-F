package io.github.daqinshihuang.sesame.model.task.antOrchard;

import org.json.JSONObject;

import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.MessageUtil;
import io.github.daqinshihuang.sesame.util.Status;

/**
 * 芭芭农场「回访奖励」领取（组件入口 patch9Visit）。
 * <p>先探测 canCollect / needManualReceive / manureCount；明确无奖或领取成功后落当日标记。
 */
public final class OrchardVisitAward {

    private static final String TAG = "OrchardVisitAward";

    private static final String FLAG_CLAIM = "orchardVisitAward::claim";
    private static final String FLAG_NOTICE = "orchardVisitAward::notice";

    private OrchardVisitAward() {
    }

    public static void claim(String userId) {
        if (Status.hasFlagToday(FLAG_CLAIM)) {
            return;
        }
        try {
            JSONObject probe = MessageUtil.newJSONObject(AntOrchardRpcCall.queryOrchardVisitAward());
            if (probe == null) {
                Log.i(TAG, "回访奖励探测无返回");
                return;
            }
            if (!Boolean.TRUE.equals(MessageUtil.checkResultCode(TAG, probe))) {
                Status.flagToday(FLAG_CLAIM, userId);
                return;
            }
            if (!probe.optBoolean("canCollect", false)) {
                if (!Status.hasFlagToday(FLAG_NOTICE)) {
                    Log.farm("芭芭农场🎁回访奖励[今日暂无可领]");
                    Status.flagToday(FLAG_NOTICE, userId);
                }
                Status.flagToday(FLAG_CLAIM, userId);
                return;
            }
            int manure = probe.optInt("manureCount", 0);
            if (probe.optBoolean("needManualReceive", false)) {
                JSONObject claim = MessageUtil.newJSONObject(AntOrchardRpcCall.receiveOrchardVisitAwardManual());
                if (claim == null) {
                    Log.i(TAG, "回访奖励领取无返回");
                    return;
                }
                if (!Boolean.TRUE.equals(MessageUtil.checkResultCode(TAG, claim))) {
                    Log.farm("芭芭农场🎁回访奖励[领取失败"
                            + claim.optString("resultDesc", claim.optString("memo", "")) + "]");
                    return;
                }
                manure = claim.optInt("manureCount", manure);
            }
            if (manure > 0) {
                Log.farm("芭芭农场🎁回访#获得[" + manure + "g]");
            } else {
                Log.farm("芭芭农场🎁回访奖励[已领取]");
            }
            Status.flagToday(FLAG_CLAIM, userId);
        } catch (Throwable t) {
            Log.i(TAG, "claim err: " + t);
        }
    }
}