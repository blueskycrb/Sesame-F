package io.github.daqinshihuang.sesame.model.task.antOrchard;

import org.json.JSONObject;

import java.util.Calendar;

import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.mtop.bridge.MtopCaller;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.Status;

/**
 * 芭芭农场「兔子自产肥料」收取：兔子每秒产 0.5g、满 50g 封顶。
 * <p>快照优先取支付宝 RPC 回包里的 selfProduct，缺失时用淘宝 H5 接口补查；
 * 6 点前不动作，每天最多收 {@value #MAX_PER_DAY} 次。
 */
public final class OrchardRabbitGain {

    private static final String TAG = "OrchardRabbitGain";

    private static final String API_COLLECT = "mtop.tmall.farm.orchard.extra.set.security";
    private static final String API_SNAPSHOT = "mtop.tmall.farm.orchard.extra.get";

    private static final String VERSION = "20260721.01";
    private static final String SOURCE = "ch_appcenter__chsub_9patch";
    private static final String TTID = "1568860058617@taobao_android_10.62.10";
    private static final String REFERER = "https://pages-fast.m.taobao.com/wow/z/hdwk/farm-ssr/tmfarm";

    private static final String FLAG_COUNT = "orchardRabbitGain::count";

    private static final int START_HOUR = 6;
    private static final int MAX_PER_DAY = 8;
    private static final double EPS = 0.01;

    private static String fmt(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    private OrchardRabbitGain() {
    }

    private static String body() {
        return "{\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"source\":\"" + SOURCE
                + "\",\"version\":\"" + VERSION + "\"}";
    }

    private static String snapshotBody() {
        return "{\"from\":\"entry\",\"requestType\":\"NORMAL\",\"sceneCode\":\"FUGUO\",\"source\":\""
                + SOURCE + "\",\"version\":\"" + VERSION + "\"}";
    }

    private static double parseAmount(JSONObject self) {
        String raw = self.optString("amount", "");
        if (raw.isEmpty()) {
            return -1;
        }
        try {
            return Double.parseDouble(raw);
        } catch (Throwable t) {
            return -1;
        }
    }

    private static double[] fetchSnapshot() {
        if (!OrchardRequestGate.allow(API_SNAPSHOT, MemberActionBudget.CAT_ORCHARD_HARVEST)) {
            return null;
        }
        try {
            String raw = MtopCaller.call(ApplicationHook.getClassLoader(), API_SNAPSHOT, "1.0",
                    snapshotBody(), "{\"referer\":\"" + REFERER + "\"}", TTID, false, true, 15000);
            OrchardRequestGate.record(raw);
            OrchardRequestGate.sleep();
            if (raw == null || raw.isEmpty()) {
                return null;
            }
            JSONObject data = new JSONObject(raw).optJSONObject("data");
            if (data == null) {
                return null;
            }
            JSONObject self = data.optJSONObject("selfProduct");
            if (self == null) {
                JSONObject extra = data.optJSONObject("extraData");
                self = extra == null ? null : extra.optJSONObject("selfProduct");
            }
            if (self == null) {
                return null;
            }
            double amount = parseAmount(self);
            int maxAmount = self.optInt("maxAmount", -1);
            return new double[]{amount, maxAmount};
        } catch (Throwable t) {
            OrchardRequestGate.recordFailure();
            Log.i(TAG, "快照补查失败: " + t);
            OrchardRequestGate.sleep();
            return null;
        }
    }

    /**
     * 按本轮快照决定收不收；快照缺失时先补查一次。
     *
     * @param userId    当前账号
     * @param amount    本轮快照 selfProduct.amount，-1 表示缺失
     * @param maxAmount 本轮快照 selfProduct.maxAmount
     */
    public static void collect(String userId, double amount, int maxAmount) {
        try {
            if (amount < 0 || maxAmount <= 0) {
                double[] snap = fetchSnapshot();
                if (snap != null) {
                    amount = snap[0];
                    maxAmount = (int) snap[1];
                }
            }
            if (amount >= 0 && maxAmount > 0 && amount + EPS < maxAmount) {
                Log.farm("芭芭农场🐰兔子[未满" + fmt(amount) + "/" + maxAmount + "g]");
                return;
            }
            if (Calendar.getInstance().get(Calendar.HOUR_OF_DAY) < START_HOUR) {
                return;
            }
            int used = Status.getIntFlagToday(FLAG_COUNT);
            if (used >= MAX_PER_DAY) {
                return;
            }
            if (!OrchardRequestGate.allow(API_COLLECT, MemberActionBudget.CAT_ORCHARD_HARVEST)) {
                return;
            }
            String raw = MtopCaller.call(ApplicationHook.getClassLoader(), API_COLLECT, "1.0",
                    body(), "{\"referer\":\"" + REFERER + "\"}", TTID, true, true, 15000);
            OrchardRequestGate.record(raw);
            OrchardRequestGate.sleep();
            if (raw == null || raw.isEmpty()) {
                Log.i(TAG, "collect 无返回, amount=" + amount);
                return;
            }
            JSONObject jo = new JSONObject(raw);
            JSONObject data = jo.optJSONObject("data");
            double collected = data == null ? 0 : data.optDouble("colletedAmount", 0);
            String left = data == null ? "" : data.optString("amount", "");
            boolean okRet = jo.optJSONArray("ret") != null
                    && jo.optJSONArray("ret").optString(0, "").startsWith("SUCCESS");
            if (okRet && (collected > 0 || "0".equals(left) || "0.00".equals(left))) {
                int got = collected > 0 ? (int) collected : (int) amount;
                Log.farm("芭芭农场🐰兔子#收取[" + got + "g]");
                Status.setIntFlagToday(FLAG_COUNT, used + 1);
            } else {
                Log.farm("芭芭农场🐰兔子收取未成功" + (data == null ? "无data" : data.toString()));
            }
        } catch (Throwable t) {
            OrchardRequestGate.recordFailure();
            Log.i(TAG, "collect err: " + t);
            OrchardRequestGate.sleep();
        }
    }
}