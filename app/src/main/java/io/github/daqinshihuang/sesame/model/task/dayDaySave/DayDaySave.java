/*
 * ===== Sesame-F 能力融合 =====
 * 本文件移植自上游：Xu (Sure-Xu)
 * 原包名：见对应上游仓库（已隔离）
 * 现包名：io.github.daqinshihuang.sesame
 * 说明：保留上游版权与原有能力，仅统一包名、导入与兼容接口。
 */
package io.github.daqinshihuang.sesame.model.task.dayDaySave;

import io.github.daqinshihuang.sesame.data.ModelFields;
import io.github.daqinshihuang.sesame.data.modelFieldExt.BooleanModelField;
import io.github.daqinshihuang.sesame.model.task.rewardSupport.IsolatedRewardTask;
import io.github.daqinshihuang.sesame.util.Log;
import org.json.JSONObject;

public final class DayDaySave extends IsolatedRewardTask {
    private BooleanModelField checkIn;

    @Override
    public String getName() {
        return "理财稳当当";
    }

    @Override
    protected void addFields(ModelFields modelFields) {
        BooleanModelField booleanModelField = new BooleanModelField("checkIn", "每日签到", false);
        this.checkIn = booleanModelField;
        modelFields.addField(booleanModelField);
    }

    @Override
    protected void execute(IsolatedRewardTask.Run run) throws Exception {
        JSONObject resp = run.query("com.alipay.ficcscenepromobff.needle.daydaysave.index", "[{\"bizScenario\":\"huangjinpiao\"}]");
        JSONObject result = resp.optJSONObject("result");
        if (result == null) {
            result = resp.optJSONObject("data");
        }
        if (result == null) {
            result = resp;
        }
        Boolean signed = signState(result);
        if (signed == null) {
            // 页面降级时服务端会给出原因，直接按「暂时无法签到」记录，不误报成功
            if (result.optBoolean("degradePage", false)) {
                String reason = result.optString("degradeReason",
                        result.optString("resultDesc", result.optString("resultMsg", "")));
                Log.record(getName() + "：页面已降级" + (reason.isEmpty() ? "" : "[" + reason + "]") + "，暂时无法签到");
            } else {
                Log.detail(getName() + " index 响应=" + result);
                Log.record(getName() + "：缺少明确签到状态，停止本轮");
            }
            return;
        }
        if (signed.booleanValue()) {
            Log.record(getName() + "：已经签到");
            return;
        }
        if (!this.checkIn.getValue().booleanValue()) {
            Log.record(getName() + "：未签到，签到开关未开启");
            return;
        }
        if (run.onceToday("signIn", "com.alipay.ficcscenepromobff.needle.daydaysave.signIn", "[{\"bizScenario\":\"huangjinpiao\"}]", new IsolatedRewardTask.Allowed() {
            @Override
            public final boolean isAllowed() {
                return DayDaySave.this.checkIn.getValue().booleanValue();
            }
        }) != null) {
            Log.record(getName() + "：签到成功");
        }
    }

    /** 兼容 result/根层级以及 boolean、"true"/"Y"/1 多种签到状态写法；无法判断返回 null。 */
    private static Boolean signState(JSONObject obj) {
        for (String key : new String[]{"hasSignIn", "signed", "todaySigned", "hasSigned"}) {
            Object value = obj.opt(key);
            if (value instanceof Boolean) {
                return (Boolean) value;
            }
            if (value instanceof String) {
                String s = ((String) value).trim();
                if ("true".equalsIgnoreCase(s) || "Y".equalsIgnoreCase(s) || "1".equals(s)) {
                    return Boolean.TRUE;
                }
                if ("false".equalsIgnoreCase(s) || "N".equalsIgnoreCase(s) || "0".equals(s)) {
                    return Boolean.FALSE;
                }
            }
            if (value instanceof Number) {
                return Boolean.valueOf(((Number) value).intValue() != 0);
            }
        }
        return null;
    }
}
