package io.github.daqinshihuang.sesame.model.task.antOrchard;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Iterator;
import java.util.Random;

import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.mtop.bridge.MtopCaller;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.Status;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 芭芭农场「队长换种」：20-30 元档高等级作物 → 换 10-20 元档。
 *
 * <p>三步全部走淘宝 H5 通道 mtop.tmall.farm.commonapi.get：
 * 可换种子列表 → 换种确认弹窗 → 真正执行。
 * <p>触发条件：我是队长；当前是 20-30 元档；等级 ≥12 且当前等级进度 ≥30%；
 * 服务端 changeSeedInfo.canChangeSeed 不为 false；今日还有换种机会。
 */
public final class OrchardChangeSeed {

    private static final String TAG = "ChangeSeed";

    private static final String API_COMMON = "mtop.tmall.farm.commonapi.get";
    private static final String BIZ_LIST = "plantTree.changeSeedList";
    private static final String BIZ_POP = "plantTree.changeSeedPop";
    private static final String BIZ_CHANGE = "plantTree.changeSeed";

    private static final String SCENE = "FUGUO";
    private static final String PLANT_ID = "SP_2025";
    private static final String HD_FROM = "tmall_farm_shouye";
    private static final String PLANT_TYPE = "ITEM";

    private static final String TAOBAO_TTID = "1568860058617@taobao_android_10.62.10";
    private static final String TAOBAO_REFERER = "https://pages-fast.m.taobao.com/wow/z/hdwk/farm-ssr/tmfarm";

    private static final String DELIVERY_10 = "farmPlant10";
    private static final String DELIVERY_20 = "farmPlant20";

    private static final double TIER_20_MIN = 20.0d;
    private static final double TIER_10_MIN = 10.0d;

    private static final int MIN_LEVEL = 12;
    private static final int POINTS_PER_LEVEL = 10000;
    private static final double MIN_PERCENT = 30.0d;

    private static final long FAIL_COOLDOWN_MS = 10 * 60 * 1000L;
    private static volatile long lastFailTime = 0L;
    private static final String FLAG_NO_CHANCE = "Orchard::changeSeedNoChance";

    private OrchardChangeSeed() {
    }

    public static int pointsInLevel(int totalPoints) {
        return totalPoints <= 0 ? 0 : totalPoints % POINTS_PER_LEVEL;
    }

    public static double percentOf(int totalPoints, double serverPercent) {
        if (serverPercent > 0d) {
            return serverPercent;
        }
        return pointsInLevel(totalPoints) / 100.0d;
    }

    public static boolean inChangeWindow(int totalPoints, double serverPercent) {
        return percentOf(totalPoints, serverPercent) >= MIN_PERCENT;
    }

    public static boolean reachChangeLevel(int curLevel) {
        return curLevel >= MIN_LEVEL;
    }

    private static String callTaobao(String dataText) {
        if (!OrchardRequestGate.allow(API_COMMON, MemberActionBudget.CAT_ORCHARD_HARVEST)) {
            return null;
        }
        try {
            JSONObject headers = new JSONObject();
            headers.put("referer", TAOBAO_REFERER);
            String resp = MtopCaller.call(ApplicationHook.getClassLoader(), API_COMMON, "1.0",
                    dataText, headers.toString(), TAOBAO_TTID, false, true, 15000);
            OrchardRequestGate.record(resp);
            OrchardRequestGate.sleep();
            return resp;
        } catch (Throwable t) {
            OrchardRequestGate.recordFailure();
            Log.i(TAG, "callTaobao err: " + t);
            OrchardRequestGate.sleep();
            return null;
        }
    }

    public static String changeSeedList(String deliveryCode) {
        try {
            JSONObject bizParam = new JSONObject();
            bizParam.put("sceneCode", SCENE);
            bizParam.put("pvuuid", System.currentTimeMillis());
            bizParam.put("deliveryCode", deliveryCode);
            bizParam.put("page", 0);
            JSONObject data = new JSONObject();
            data.put("sceneCode", SCENE);
            data.put("bizType", BIZ_LIST);
            data.put("bizParam", bizParam.toString());
            return callTaobao(data.toString());
        } catch (Throwable t) {
            Log.i(TAG, "changeSeedList err: " + t);
            return null;
        }
    }

    static String deliveryOfTier(int tier) {
        return tier >= 20 ? DELIVERY_20 : DELIVERY_10;
    }

    public static String changeSeedList() {
        return changeSeedList(DELIVERY_10);
    }

    static int tierOfEnum(String priceValue) {
        String v = priceValue == null ? "" : priceValue.toUpperCase();
        if (v.contains("TWENTY")) {
            return 20;
        }
        if (v.contains("ELEVEN")) {
            return 10;
        }
        if (v.contains("FIVE")) {
            return 5;
        }
        return 0;
    }

    static int tierOfPrice(double price) {
        if (price >= TIER_20_MIN) {
            return 20;
        }
        if (price >= TIER_10_MIN) {
            return 10;
        }
        if (price > 0) {
            return 5;
        }
        return 0;
    }

    public static int tierOfCurrent(String priceValue, double price) {
        int t = tierOfEnum(priceValue);
        return t != 0 ? t : tierOfPrice(price);
    }

    static int tierOfItem(String priceValue, double price) {
        int t = tierOfPrice(price);
        return t != 0 ? t : tierOfEnum(priceValue);
    }

    private static double priceOf(JSONObject jo) {
        if (jo == null) {
            return -1;
        }
        try {
            String s = jo.optString("virtualValue", "");
            if (s.isEmpty()) {
                s = jo.optString("promotionPriceYuan", "");
            }
            if (s.isEmpty()) {
                return -1;
            }
            return Double.parseDouble(s.trim());
        } catch (Throwable t) {
            return -1;
        }
    }

    private static String tierName(int tier) {
        switch (tier) {
            case 5:
                return "5-10元档";
            case 10:
                return "10-20元档";
            case 20:
                return "20-30元档";
            default:
                return "档位未知";
        }
    }

    private static String changeSeedApi(String bizType, String seedCode, String plantId) {
        try {
            JSONObject bizParam = new JSONObject();
            bizParam.put("sceneCode", SCENE);
            bizParam.put("plantId", plantId == null || plantId.isEmpty() ? PLANT_ID : plantId);
            bizParam.put("hdFrom", HD_FROM);
            bizParam.put("seedCode", seedCode == null ? "" : seedCode);
            bizParam.put("plantType", PLANT_TYPE);
            JSONObject data = new JSONObject();
            data.put("sceneCode", SCENE);
            data.put("bizType", bizType);
            data.put("bizParam", bizParam.toString());
            return callTaobao(data.toString());
        } catch (Throwable t) {
            Log.i(TAG, "changeSeedApi err bizType=" + bizType + ": " + t);
            return null;
        }
    }

    /**
     * 判定并执行换种；不满足条件时纯本地返回、零请求。
     *
     * @return true 表示换种成功，调用方应把施肥进度清零并继续施肥
     */
    public static boolean changeSeedIfNeeded(boolean captain, int curLevel, int totalPoints,
                                             double curPercent, String curValue, double curPrice,
                                             String curName, String curSeedCode, int targetTier,
                                             Boolean canChangeSeed) {
        try {
            if (!captain) {
                return false;
            }
            int curTier = tierOfCurrent(curValue, curPrice);
            if (curTier != 20) {
                return false;
            }
            double pct = percentOf(totalPoints, curPercent);
            if (curLevel < MIN_LEVEL || pct < MIN_PERCENT) {
                return false;
            }
            if (canChangeSeed != null && !canChangeSeed) {
                Log.i(TAG, "换种跳过：服务端未开放");
                return false;
            }
            if (System.currentTimeMillis() - lastFailTime < FAIL_COOLDOWN_MS) {
                return false;
            }
            if (Status.hasFlagToday(FLAG_NO_CHANCE)) {
                return false;
            }

            int dstTier = targetTier >= 20 ? 20 : 10;
            Log.farm("芭芭农场🔄换种[条件满足][队长" + tierName(curTier) + " lv" + curLevel + " "
                    + String.format("%.2f", pct) + "%][目标" + tierName(dstTier) + "]");
            String listResp = changeSeedList(deliveryOfTier(dstTier));
            dump("list.resp", listResp);
            if (listResp == null) {
                lastFailTime = System.currentTimeMillis();
                Log.farm("芭芭农场🔄换种失败[种子列表无返回]");
                return false;
            }
            JSONObject listRoot;
            try {
                listRoot = new JSONObject(listResp);
            } catch (Throwable t) {
                lastFailTime = System.currentTimeMillis();
                Log.farm("芭芭农场🔄换种失败[种子列表解析失败]");
                return false;
            }
            String listRet = firstRet(listRoot);
            if (!listRet.isEmpty() && !listRet.startsWith("SUCCESS")) {
                lastFailTime = System.currentTimeMillis();
                Log.farm("芭芭农场🔄换种失败[列表:" + listRet + "]");
                return false;
            }
            JSONArray seedList = findArray(listRoot, "seedList", 0);
            if (seedList == null || seedList.length() == 0) {
                lastFailTime = System.currentTimeMillis();
                Log.farm("芭芭农场🔄换种失败[可换种子为空]");
                return false;
            }
            int restChance = findInt(listRoot, "restChangeCount", 0);
            if (restChance == 0 && listRoot.toString().contains("restChangeCount")) {
                Log.farm("芭芭农场🔄换种跳过[今日换种机会已用完]");
                Status.flagToday(FLAG_NO_CHANCE);
                return false;
            }

            String targetCode = "";
            String targetName = "";
            double targetPrice = -1;
            for (int i = 0; i < seedList.length(); i++) {
                if (OrchardRequestGate.isStopped()) {
                    break;
                }
                JSONObject item = seedList.optJSONObject(i);
                if (item == null || item.length() == 0) {
                    continue;
                }
                String code = item.optString("seedCode", "");
                if (code.isEmpty() || code.equalsIgnoreCase(curSeedCode)) {
                    continue;
                }
                if (tierOfItem(item.optString("priceValue", ""), priceOf(item)) != dstTier) {
                    continue;
                }
                String gs = item.optString("goodsStatus", "").toUpperCase();
                if (gs.contains("SOLD") || gs.contains("OFF") || gs.contains("EMPTY")) {
                    continue;
                }
                double p = priceOf(item);
                if (targetCode.isEmpty() || p > targetPrice) {
                    targetCode = code;
                    targetName = item.optString("title", item.optString("seedName", code));
                    targetPrice = p;
                }
            }
            if (targetCode.isEmpty()) {
                for (int i = 0; i < seedList.length(); i++) {
                    if (OrchardRequestGate.isStopped()) {
                        break;
                    }
                    JSONObject item = seedList.optJSONObject(i);
                    if (item == null) {
                        continue;
                    }
                    String code = item.optString("seedCode", "");
                    if (code.isEmpty() || code.equalsIgnoreCase(curSeedCode)) {
                        continue;
                    }
                    String gs = item.optString("goodsStatus", "").toUpperCase();
                    if (gs.contains("SOLD") || gs.contains("OFF") || gs.contains("EMPTY")) {
                        continue;
                    }
                    targetCode = code;
                    targetName = item.optString("title", item.optString("seedName", code));
                    break;
                }
            }
            if (targetCode.isEmpty()) {
                lastFailTime = System.currentTimeMillis();
                Log.farm("芭芭农场🔄换种失败[列表无目标档位种子]");
                return false;
            }

            String curDesc = (curName == null || curName.isEmpty() ? "当前作物" : curName)
                    + "~lv" + curLevel + "-" + String.format("%.2f", pct) + "%";
            Log.farm("芭芭农场🔄换种开始[" + curDesc + "->" + targetName
                    + (targetPrice > 0 ? " " + String.format("%.1f元", targetPrice) : "") + "]");

            OrchardRequestGate.pause(new Random().nextInt(1200) + 1800);
            String popResp = changeSeedApi(BIZ_POP, targetCode, PLANT_ID);
            dump("pop.resp seed=" + targetCode, popResp);
            if (popResp == null) {
                lastFailTime = System.currentTimeMillis();
                Log.farm("芭芭农场🔄换种失败[弹窗无返回]");
                return false;
            }
            String popRet = firstRet(new JSONObject(popResp));
            if (!popRet.isEmpty() && !popRet.startsWith("SUCCESS")) {
                lastFailTime = System.currentTimeMillis();
                Log.farm("芭芭农场🔄换种失败[弹窗:" + popRet + "]");
                return false;
            }

            OrchardRequestGate.pause(new Random().nextInt(1200) + 1800);
            String changeResp = changeSeedApi(BIZ_CHANGE, targetCode, PLANT_ID);
            dump("change.resp seed=" + targetCode, changeResp);
            if (changeResp == null) {
                lastFailTime = System.currentTimeMillis();
                Log.farm("芭芭农场🔄换种失败[执行无返回]");
                return false;
            }
            JSONObject changeRoot = new JSONObject(changeResp);
            String changeRet = firstRet(changeRoot);
            if (!isSucceed(changeRoot) || (!changeRet.isEmpty() && !changeRet.startsWith("SUCCESS"))) {
                lastFailTime = System.currentTimeMillis();
                String msg = changeRet.isEmpty() ? changeRoot.optString("resultDesc", "未知错误") : changeRet;
                Log.farm("芭芭农场🔄换种失败[" + msg + "]");
                return false;
            }

            JSONObject newTree = findObject(changeRoot, "newTreeInfo", 0);
            String newName = newTree != null ? newTree.optString("seedName", targetName) : targetName;
            int newLevel = newTree != null ? newTree.optInt("level", -1) : -1;
            Log.farm("芭芭农场🔄换种成功[" + curDesc + " -> " + newName
                    + (newLevel > 0 ? " lv" + newLevel : "") + "]");
            return true;
        } catch (Throwable t) {
            lastFailTime = System.currentTimeMillis();
            Log.i(TAG, "changeSeedIfNeeded err: " + t);
            return false;
        }
    }

    private static String firstRet(JSONObject jo) {
        try {
            JSONArray ret = jo.optJSONArray("ret");
            if (ret != null && ret.length() > 0) {
                return ret.optString(0, "");
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static boolean isSucceed(JSONObject jo) {
        try {
            if (jo.has("succeed")) {
                return jo.optBoolean("succeed", false);
            }
            JSONObject holder = findHolder(jo, "succeed", 0);
            if (holder != null) {
                return holder.optBoolean("succeed", false);
            }
            return jo.optBoolean("success", false);
        } catch (Throwable t) {
            return false;
        }
    }

    private static int findInt(JSONObject jo, String key, int depth) {
        if (jo == null || depth > 6) {
            return -1;
        }
        if (jo.has(key)) {
            return jo.optInt(key, -1);
        }
        Iterator<String> keys = jo.keys();
        while (keys.hasNext()) {
            if (OrchardRequestGate.isStopped()) {
                break;
            }
            JSONObject child = jo.optJSONObject(keys.next());
            if (child != null) {
                int r = findInt(child, key, depth + 1);
                if (r >= 0) {
                    return r;
                }
            }
        }
        return -1;
    }

    private static JSONArray findArray(JSONObject jo, String key, int depth) {
        if (jo == null || depth > 6) {
            return null;
        }
        JSONArray arr = jo.optJSONArray(key);
        if (arr != null && arr.length() > 0) {
            return arr;
        }
        Iterator<String> keys = jo.keys();
        while (keys.hasNext()) {
            if (OrchardRequestGate.isStopped()) {
                break;
            }
            JSONObject child = jo.optJSONObject(keys.next());
            if (child != null) {
                JSONArray r = findArray(child, key, depth + 1);
                if (r != null) {
                    return r;
                }
            }
        }
        return null;
    }

    private static JSONObject findObject(JSONObject jo, String key, int depth) {
        if (jo == null || depth > 6) {
            return null;
        }
        JSONObject v = jo.optJSONObject(key);
        if (v != null) {
            return v;
        }
        Iterator<String> keys = jo.keys();
        while (keys.hasNext()) {
            if (OrchardRequestGate.isStopped()) {
                break;
            }
            JSONObject child = jo.optJSONObject(keys.next());
            if (child != null) {
                JSONObject r = findObject(child, key, depth + 1);
                if (r != null) {
                    return r;
                }
            }
        }
        return null;
    }

    private static JSONObject findHolder(JSONObject jo, String key, int depth) {
        if (jo == null || depth > 6) {
            return null;
        }
        if (jo.has(key)) {
            return jo;
        }
        Iterator<String> keys = jo.keys();
        while (keys.hasNext()) {
            if (OrchardRequestGate.isStopped()) {
                break;
            }
            JSONObject child = jo.optJSONObject(keys.next());
            if (child != null) {
                JSONObject r = findHolder(child, key, depth + 1);
                if (r != null) {
                    return r;
                }
            }
        }
        return null;
    }

    static void dump(String tag, String text) {
        try {
            String s = text == null ? "null" : text;
            if (s.length() > 1200) {
                s = s.substring(0, 1200) + "...(" + s.length() + ")";
            }
            Log.debug("[换种] " + tag + " " + s);
        } catch (Throwable ignored) {
        }
    }
}