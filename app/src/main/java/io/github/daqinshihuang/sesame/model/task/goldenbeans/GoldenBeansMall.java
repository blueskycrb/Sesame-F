package io.github.daqinshihuang.sesame.model.task.goldenbeans;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Map;

import io.github.daqinshihuang.sesame.entity.AlipayGoldenBeansMallItem;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.Status;
import io.github.daqinshihuang.sesame.util.TodayLedger;
import io.github.daqinshihuang.sesame.util.idMap.GoldenBeansMallItemMap;

/**
 * 金豆商城（芭芭农场金豆罐兑换页）的权益兑换。
 * <p>
 * 纯金豆判据：多数商品带 {@code moneyPrice}（0.01 元附加费），纯金豆商品没有该字段。
 * 所需罐数 = {@code price.cent} / 100，余额取主页 {@code jarInfo.jarCount}。
 * 兑换按 {@code itemInfoVOList[].skuModelList[]} 的 spuId + skuId 提交。
 */
public final class GoldenBeansMall {

    /** 候选同步的当日标记：可兑状态每天变化，无需每轮重扫 */
    private static final String FLAG_CATALOGUE = "goldenBeans::mallCatalogue";
    /** 每日兑换次数标记前缀（按商品名） */
    private static final String FLAG_EXCHANGE_PREFIX = "goldenBeans::mallExchange::";
    /** 单商品当日不可兑标记前缀（服务端返回过额度上限/已兑完） */
    private static final String FLAG_EXCHANGE_BLOCK_PREFIX = "goldenBeans::mallExchangeBlock::";
    /** 单轮兑换次数封顶，防止勾选过多时连续下单 */
    private static final int MAX_EXCHANGE_PER_RUN = 5;
    private static final int PAGE_SIZE = 20;

    private GoldenBeansMall() {
    }

    /** 同步候选并兑换已勾选的商品；列表无条件同步，兑换受开关控制 */
    public static boolean run(int interval, Map<String, Integer> selected, boolean exchangeEnabled) {
        try {
            // 当日已同步过候选且本轮不兑换：无需再拉商城列表（原 FLAG_CATALOGUE 只写不读）
            if (!exchangeEnabled && GoldenBeansSupport.hasFlagToday(FLAG_CATALOGUE)) {
                Log.i(GoldenBeansSupport.TAG, "金豆商城⏭️当日可兑列表已同步#跳过拉取");
                return true;
            }
            JSONArray items = fetchItems(interval);
            if (items == null) {
                return false;
            }
            int added = syncCatalogue(items);
            // 兑换关闭 / 未勾选权益都是用户配置的稳定状态，每轮相同；静默（列表已同步，供配置页勾选）
            if (!exchangeEnabled) {
                return true;
            }
            if (selected == null || selected.isEmpty()) {
                return true;
            }
            int exchanged = 0;
            for (int i = 0; i < items.length() && exchanged < MAX_EXCHANGE_PER_RUN; i++) {
                if (GoldenBeansRequestGate.isStopped()) {
                    Log.record("金豆商城⏸️请求闸门熔断[" + GoldenBeansRequestGate.stopDetail()
                            + "]#本轮剩余兑换跳过");
                    break;
                }
                JSONObject item = items.optJSONObject(i);
                if (item == null) {
                    continue;
                }
                String name = item.optString("spuName", "");
                if (name.isEmpty() || !selected.containsKey(name)) {
                    continue;
                }
                if (exchange(interval, item, selected.get(name))) {
                    exchanged++;
                }
            }
            Log.goldenBeans("金豆商城🛒本轮兑换[" + exchanged + "]项");
            return true;
        } catch (Throwable th) {
            Log.i(GoldenBeansSupport.TAG, "mall err:");
            Log.printStackTrace(GoldenBeansSupport.TAG, th);
            return false;
        }
    }

    /** 拉取商城商品并摊平为兑换视图（每个 spu 只取第一个规格） */
    private static JSONArray fetchItems(int interval) throws Exception {
        GoldenBeansSupport.pause(interval);
        JSONObject jo = GoldenBeansSupport.parse(GoldenBeansSupport.cachedMallItems(0, PAGE_SIZE));
        if (!GoldenBeansSupport.ok(jo)) {
            Log.goldenBeans("金豆商城⚠️商品列表获取失败[" + GoldenBeansSupport.describe(jo) + "]");
            return null;
        }
        JSONArray itemList = jo.optJSONArray("itemInfoVOList");
        if (itemList == null) {
            Log.goldenBeans("金豆商城⚠️商品列表结构异常");
            return null;
        }
        JSONArray result = new JSONArray();
        for (int i = 0; i < itemList.length(); i++) {
            JSONObject spu = itemList.optJSONObject(i);
            if (spu == null) {
                continue;
            }
            JSONArray skuList = spu.optJSONArray("skuModelList");
            if (skuList == null || skuList.length() == 0) {
                continue;
            }
            JSONObject sku = skuList.optJSONObject(0);
            if (sku == null) {
                continue;
            }
            JSONObject price = sku.optJSONObject("price");
            JSONObject moneyPrice = sku.optJSONObject("moneyPrice");
            JSONObject view = new JSONObject();
            view.put("spuName", spu.optString("spuName", ""));
            view.put("spuId", spu.optString("spuId", ""));
            view.put("skuId", sku.optString("skuId", ""));
            view.put("skuName", sku.optString("skuName", ""));
            view.put("cost", price != null ? price.optInt("cent", -1) / 100 : -1);
            view.put("needMoney", moneyPrice != null && moneyPrice.optInt("cent", 0) > 0);
            view.put("dayLeft", sku.optInt("userDayLeftAmount", -1));
            result.put(view);
        }
        return result;
    }

    /** 登记可兑商品为配置候选；用 spuName 作键，避免每日次数变化导致勾选失效 */
    private static int syncCatalogue(JSONArray items) {
        if (GoldenBeansSupport.hasFlagToday(FLAG_CATALOGUE)) {
            return 0; // 当日已同步过：不重复 load/add/save
        }
        GoldenBeansMallItemMap.load();
        int added = 0;
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) {
                continue;
            }
            String name = item.optString("spuName", "");
            if (name.isEmpty() || GoldenBeansMallItemMap.get(name) != null) {
                continue;
            }
            GoldenBeansMallItemMap.add(name, name);
            added++;
        }
        boolean saved = added == 0 || GoldenBeansMallItemMap.save();
        if (saved) {
            if (added > 0) {
                AlipayGoldenBeansMallItem.clear();
                Log.goldenBeans("同步权益🉑金豆商城可兑列表[新增" + added + "]");
            }
            GoldenBeansSupport.flagToday(FLAG_CATALOGUE);
        }
        return added;
    }

    /**
     * 兑换单个商品：纯金豆与当日次数过滤 → 每日限次 → 罐余额预检 → canBuy → 订单回查。
     *
     * @param dailyLimit 该商品每日兑换次数，0 表示不限
     */
    private static boolean exchange(int interval, JSONObject item, int dailyLimit) throws Exception {
        String name = item.optString("spuName", "");
        String spuId = item.optString("spuId", "");
        String skuId = item.optString("skuId", "");
        int cost = item.optInt("cost", -1);
        int dayLeft = item.optInt("dayLeft", -1);
        if (spuId.isEmpty() || skuId.isEmpty()) {
            return false;
        }
        // 服务端明确返回过「今日上限/已兑完」的商品，当天不再重复下单
        if (GoldenBeansSupport.hasFlagToday(FLAG_EXCHANGE_BLOCK_PREFIX + name)) {
            return false;
        }
        if (item.optBoolean("needMoney", false)) {
            Log.goldenBeans("金豆商城⏭️跳过需附加人民币商品[" + name + "]");
            return false;
        }
        if (dayLeft == 0) {
            Log.goldenBeans("金豆商城⏭️今日已兑完[" + name + "]");
            return false;
        }
        if (dailyLimit > 0) {
            int done = GoldenBeansSupport.getIntFlagToday(FLAG_EXCHANGE_PREFIX + name);
            if (done >= dailyLimit) {
                Log.goldenBeans("金豆商城⏭️已达每日兑换次数[" + name + "#" + done + "/" + dailyLimit + "]");
                return false;
            }
        }
        if (cost > 0) {
            int jars = jarCount(interval);
            if (jars >= 0 && jars < cost) {
                Log.goldenBeans("金豆商城⏭️金豆罐不足[" + name + "]#需[" + cost + "罐]余[" + jars + "罐]");
                return false;
            }
        }
        try {
            int before = orderCount(interval);
            GoldenBeansSupport.pause(interval);
            TodayLedger.estimate("提交商城兑换[" + name + "]，标价"
                    + (cost >= 0 ? cost + "罐" : "未知") + "；以订单确认为准");
            JSONObject jo = GoldenBeansSupport.parse(goldenbeansRpcCall.mallExchange(spuId, skuId));
            GoldenBeansResultPolicy.Outcome outcome = GoldenBeansResultPolicy.classify(jo);
            if (!GoldenBeansResultPolicy.isSuccessLike(outcome)) {
                TodayLedger.failure("商城兑换[" + name + "]：" + GoldenBeansSupport.describe(jo));
                Log.goldenBeans("金豆商城🎁兑换失败[" + name + "]#" + GoldenBeansSupport.describe(jo)
                        + "][" + outcome + "]");
                if (GoldenBeansResultPolicy.shouldStopDay(outcome)) {
                    // 单个商品额度用尽：只停该商品，不拖累同轮其它商品
                    GoldenBeansSupport.flagToday(FLAG_EXCHANGE_BLOCK_PREFIX + name);
                }
                return false;
            }
            // 成功体可能整体包在 data 下（本项目其它接口多为该形态），canBuy / orderNo 同层取值
            JSONObject data = jo.optJSONObject("data");
            boolean hasCanBuyAtRoot = jo.has("canBuy");
            boolean hasCanBuyInData = data != null && data.has("canBuy");
            boolean canBuy = hasCanBuyAtRoot ? jo.optBoolean("canBuy", false)
                    : (hasCanBuyInData && data.optBoolean("canBuy", false));
            if (!canBuy) {
                // 区分「服务端明确拒绝」与「响应里没有 canBuy 字段」，后者说明字段层级还有别的可能
                Log.goldenBeans("金豆商城⏭️服务端判定不可兑[" + name + "]#"
                        + (hasCanBuyAtRoot || hasCanBuyInData ? "canBuy=false" : "响应未返回canBuy字段"));
                // 文案判为额度/上限才整天跳过该商品；结构异常不写标记，下轮还能重试
                GoldenBeansResultPolicy.Outcome canBuyOutcome = GoldenBeansResultPolicy.classify(
                        GoldenBeansResultPolicy.codeOf(jo), GoldenBeansResultPolicy.descOf(jo));
                if (GoldenBeansResultPolicy.shouldStopDay(canBuyOutcome)) {
                    GoldenBeansSupport.flagToday(FLAG_EXCHANGE_BLOCK_PREFIX + name);
                }
                return false;
            }
            // 订单列表只取首页 20 条：满页之后新订单不会让条数增加，原判定会把成功当失败，
            // 命中一次就再也不敢记次数。优先用响应里的订单号确认落单，没有才回退到前后条数对比
            String orderNo = jo.optString("orderNo", "");
            if (orderNo.isEmpty() && data != null) {
                orderNo = data.optString("orderNo", "");
            }
            if (orderNo.isEmpty()) {
                int after = orderCount(interval);
                if (after <= before) {
                    Log.record("金豆商城⚠️兑换未落单[" + name + "]#订单数未增加");
                    return false;
                }
            }
            TodayLedger.actual("商城兑换商品", 1, "件", "[" + name + "]订单已确认"
                    + (orderNo.isEmpty() ? "（订单数增加）" : "（" + orderNo + "）")
                    + (cost >= 0 ? "，实耗" + cost + "罐" : "，消耗未返回"));
            if (cost >= 0) {
                TodayLedger.actual("商城消耗金豆罐", cost, "罐", null);
            }
            Log.goldenBeans("金豆商城🎁兑换[" + name + "]#花费[" + cost + "罐]#订单[" + orderNo + "]");
            GoldenBeansSupport.setIntFlagToday(FLAG_EXCHANGE_PREFIX + name, GoldenBeansSupport.getIntFlagToday(FLAG_EXCHANGE_PREFIX + name) + 1);
            // 兑换改变金豆罐余额与商品剩余次数：主页与商城列表快照作废
            GoldenBeansSupport.invalidateHome(GoldenBeansEntry.FARM);
            GoldenBeansSupport.homeCache().invalidate(GoldenBeansHomeCache.KEY_MALL_ITEMS);
            return true;
        } catch (Throwable th) {
            Log.i(GoldenBeansSupport.TAG, "mall exchange err:");
            Log.printStackTrace(GoldenBeansSupport.TAG, th);
            return false;
        }
    }

    /** 商城订单条数；失败按 0 计，仅作兑换前后对比 */
    private static int orderCount(int interval) throws Exception {
        GoldenBeansSupport.pause(interval);
        JSONObject jo = GoldenBeansSupport.parse(goldenbeansRpcCall.mallOrders(1, 20));
        if (!GoldenBeansSupport.ok(jo)) {
            return 0;
        }
        JSONArray orders = jo.optJSONArray("orderInfos");
        if (orders == null) {
            // 与兑换接口一致：订单列表也可能包在 data 下
            JSONObject data = jo.optJSONObject("data");
            orders = data != null ? data.optJSONArray("orderInfos") : null;
        }
        return orders != null ? orders.length() : 0;
    }

    /** 当前持有的金豆罐数；查询失败返回 -1 表示未知，此时不拦兑换 */
    private static int jarCount(int interval) throws Exception {
        GoldenBeansSupport.pause(interval);
        JSONObject jo = GoldenBeansSupport.cachedHome(GoldenBeansEntry.FARM);
        if (!GoldenBeansSupport.ok(jo)) {
            return -1;
        }
        JSONObject jarInfo = GoldenBeansSupport.findObject(jo, "jarInfo");
        return jarInfo != null ? jarInfo.optInt("jarCount", -1) : -1;
    }
}