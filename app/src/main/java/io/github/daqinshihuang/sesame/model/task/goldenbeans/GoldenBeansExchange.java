package io.github.daqinshihuang.sesame.model.task.goldenbeans;

import org.json.JSONObject;

import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.Status;
import io.github.daqinshihuang.sesame.util.TodayLedger;

/**
 * 金豆兑换处理：两个入口共用 {@code goldenbean.manureExchange}，农场入口消耗肥料、炼金入口消耗芝麻粒。
 * <p>
 * 请求参数 {@code exchangeBeanAmount} 是希望换到的金豆数（不是消耗量），实际到账以 {@code beanDelta} 为准；
 * 兑换量 = min(服务端可兑换额度, 配置的单日上限剩余)，上限 0 表示不限。
 */
public final class GoldenBeansExchange {

    /** 当日肥料换豆已获得的金豆数（与芝麻粒路径语义对齐；农场入口费:豆=1:1） */
    private static final String FLAG_MANURE_AMOUNT = "goldenBeans::manureExchangeBeanAmount";
    /** 当日芝麻粒换豆已获得的金豆数 */
    private static final String FLAG_SESAME_BEAN_AMOUNT = "goldenBeans::sesameExchangeBeanAmount";
    /** 当日肥料换豆达到服务端上限：整天不再重试 */
    private static final String FLAG_MANURE_DAY_STOP = "goldenBeans::manureExchangeDayStop";
    /** 当日芝麻粒换豆达到服务端上限：整天不再重试 */
    private static final String FLAG_SESAME_DAY_STOP = "goldenBeans::sesameExchangeDayStop";

    private GoldenBeansExchange() {
    }

    /**
     * 肥料换豆（农场入口）。
     *
     * @param dailyLimit 单日消耗肥料上限，0 表示不限
     */
    public static void exchangeManure(int interval, int dailyLimit) {
        try {
            if (GoldenBeansRequestGate.isStopped()) {
                Log.record("金豆换豆⏸️请求闸门熔断[" + GoldenBeansRequestGate.stopDetail() + "]#本轮跳过");
                return;
            }
            if (GoldenBeansSupport.hasFlagToday(FLAG_MANURE_DAY_STOP)) {
                Log.i(GoldenBeansSupport.TAG, "金豆换豆⏸️今日已达兑换上限#跳过");
                return;
            }
            JSONObject indexJo = GoldenBeansSupport.cachedHome(GoldenBeansEntry.FARM);
            if (!GoldenBeansSupport.ok(indexJo)) {
                Log.goldenBeans("金豆换豆⚠️资格查询失败[" + GoldenBeansSupport.describe(indexJo) + "]");
                return;
            }
            JSONObject info = indexJo.optJSONObject("manureExchangeInfo");
            if (info == null) {
                Log.goldenBeans("金豆换豆⚠️响应缺少兑换信息");
                return;
            }
            boolean farmOpened = info.optBoolean("farmOpened", false);
            boolean pageOpened = info.optBoolean("pageOpened", false);
            boolean taobaoBinding = info.optBoolean("taobaoBinding", false);
            int currentManure = info.optInt("currentManure", 0);
            int effectiveExchangeManure = info.optInt("effectiveExchangeManure", 0);
            int minExchangeAmount = info.optInt("minExchangeAmount", 0);
            int remainQuota = info.optInt("remainQuota", 0);
            // 农场入口费:豆汇率，当前为1:1；显式乘入与芝麻粒路径保持一致
            int beanReward = info.optInt("beanReward", 1);
            TodayLedger.snapshot("农场可兑肥料", currentManure + "g");
            TodayLedger.snapshot("换豆剩余额度", remainQuota + "豆");

            if (!farmOpened || !pageOpened || !taobaoBinding) {
                Log.i(GoldenBeansSupport.TAG, "金豆换豆⚠️资格未满足#跳过");
                return;
            }
            if (minExchangeAmount <= 0) {
                Log.i(GoldenBeansSupport.TAG, "金豆换豆⚠️最低兑换量无效#跳过");
                return;
            }

            int exchangedToday = GoldenBeansSupport.getIntFlagToday(FLAG_MANURE_AMOUNT);
            // 服务端可兑换金豆：(当前肥料 / 有效可兑换量) × beanReward / 剩余额度 三者最小值，再按用户上限收敛
            // beanReward=1(1:1)，此处显式乘入以与芝麻粒路径对齐，后续汇率变化时无需改调用方
            long serverLimitLong = Math.min((long) remainQuota,
                    Math.min((long) currentManure * beanReward, (long) effectiveExchangeManure * beanReward));
            long userRemaining = dailyLimit > 0
                    ? (long) Math.max(dailyLimit - exchangedToday, 0) : Long.MAX_VALUE;
            long availableLong = Math.max(Math.min(serverLimitLong, userRemaining), 0);
            int reserved = (int) Math.min(availableLong, Integer.MAX_VALUE);
            if (reserved <= 0) {
                Log.i(GoldenBeansSupport.TAG, "金豆换豆⏸️可兑换额度不足#跳过");
                return;
            }
            if (reserved < minExchangeAmount) {
                Log.i(GoldenBeansSupport.TAG, "金豆换豆⏸️可兑换[" + reserved + "]低于服务端最低["
                        + minExchangeAmount + "]#本轮不换");
                return;
            }

            GoldenBeansSupport.pause(interval);
            TodayLedger.estimate("肥料换豆请求" + reserved + "豆；请求量不是实际到账");
            JSONObject exchangeResponse = GoldenBeansSupport.parse(goldenbeansRpcCall.exchangeBean(reserved));
            GoldenBeansResultPolicy.Outcome outcome = GoldenBeansResultPolicy.classify(exchangeResponse);
            if (!GoldenBeansResultPolicy.isSuccessLike(outcome)) {
                TodayLedger.failure("肥料换豆：" + GoldenBeansSupport.describe(exchangeResponse));
                Log.goldenBeans("金豆换豆⚠️失败[" + GoldenBeansSupport.describe(exchangeResponse)
                        + "][" + outcome + "]");
                if (GoldenBeansResultPolicy.shouldStopDay(outcome)) {
                    // 只有额度/次数上限写整日标记；繁忙/网络不写，下轮可重试
                    GoldenBeansSupport.flagToday(FLAG_MANURE_DAY_STOP);
                }
                return;
            }
            int beanDelta = exchangeResponse.optInt("beanDelta", 0);
            if (beanDelta <= 0) {
                Log.goldenBeans("金豆换豆⚠️响应缺少有效到账信息#不记录额度");
                return;
            }
            int manureCost = exchangeResponse.optInt("manureCost", -1);
            TodayLedger.actual("兑换获得金豆", beanDelta, "豆", "肥料兑换：请求" + reserved
                    + "豆，实际到账" + beanDelta + "豆，"
                    + (manureCost >= 0 ? "实耗" + manureCost + "g肥料" : "服务端未返回肥料消耗"));
            if (manureCost >= 0) {
                TodayLedger.actual("兑换消耗肥料", manureCost, "g", null);
            }
            Log.goldenBeans("金豆换豆🌱请求[" + reserved + "豆]消耗["
                    + manureCost + "肥料]#获得[" + beanDelta + "豆]");
            GoldenBeansSupport.setIntFlagToday(FLAG_MANURE_AMOUNT, exchangedToday + beanDelta);
            // 兑换改变肥料余额/剩余额度：失效主页与金豆罐
            GoldenBeansSupport.invalidateHome(GoldenBeansEntry.FARM);
            GoldenBeansSupport.pause(interval);
            goldenbeansRpcCall.pull("JAR_INFO", "EXCHANGE_MANURE", "TASK_LIST");
        } catch (Throwable th) {
            Log.i(GoldenBeansSupport.TAG, "exchangeManure err:");
            Log.printStackTrace(GoldenBeansSupport.TAG, th);
        }
    }

    /**
     * 芝麻粒换豆（芝麻炼金入口）。
     *
     * @param dailyBeanLimit 单日可兑换金豆数上限，0 表示不限
     * @param reserveManure  兑换后至少保留的芝麻粒数量，0 表示不限（原「会员-炼金金豆」的同名能力，合并到本模块）
     */
    public static void exchangeSesame(int interval, int dailyBeanLimit, int reserveManure) {
        try {
            if (GoldenBeansRequestGate.isStopped()) {
                Log.record("金豆芝麻粒换豆⏸️请求闸门熔断[" + GoldenBeansRequestGate.stopDetail() + "]#本轮跳过");
                return;
            }
            if (GoldenBeansSupport.hasFlagToday(FLAG_SESAME_DAY_STOP)) {
                Log.i(GoldenBeansSupport.TAG, "金豆芝麻粒换豆⏸️今日已达兑换上限#跳过");
                return;
            }
            JSONObject indexJo = GoldenBeansSupport.cachedHome(GoldenBeansEntry.ALCHEMY);
            if (!GoldenBeansSupport.ok(indexJo)) {
                Log.goldenBeans("金豆芝麻粒换豆⚠️资格查询失败[" + GoldenBeansSupport.describe(indexJo) + "]");
                return;
            }
            JSONObject info = indexJo.optJSONObject("manureExchangeInfo");
            if (info == null) {
                Log.goldenBeans("金豆芝麻粒换豆⚠️响应缺少兑换信息");
                return;
            }
            boolean pageOpened = info.optBoolean("pageOpened", false);
            int beanReward = info.optInt("beanReward", 0);
            int currentManure = info.optInt("currentManure", 0);
            int effectiveExchangeManure = info.optInt("effectiveExchangeManure", 0);
            int minExchangeAmount = info.optInt("minExchangeAmount", 0);
            int remainQuota = info.optInt("remainQuota", 0);
            int exchangedToday = GoldenBeansSupport.getIntFlagToday(FLAG_SESAME_BEAN_AMOUNT);
            TodayLedger.snapshot("炼金芝麻粒余额", currentManure + "粒");
            TodayLedger.snapshot("炼金换豆剩余额度", remainQuota + "豆");

            // 服务端可兑换金豆：剩余额度 / 当前芝麻粒可换 / 有效芝麻粒可换 三者最小值，再按用户下限与单日上限收敛
            long serverLimit = Math.min((long) remainQuota,
                    Math.min((long) currentManure * beanReward, (long) effectiveExchangeManure * beanReward));
            // 「保留芝麻粒」下限：兑换后剩余芝麻粒不得低于该值，先按可用芝麻粒收敛
            if (reserveManure > 0) {
                long maxByReserve = (long) Math.max(currentManure - reserveManure, 0) * beanReward;
                serverLimit = Math.min(serverLimit, maxByReserve);
            }
            long userRemaining = dailyBeanLimit > 0
                    ? Math.max(dailyBeanLimit - exchangedToday, 0) : Long.MAX_VALUE;
            long available = Math.max(Math.min(serverLimit, userRemaining), 0);

            // 资格快照（芝麻粒/额度/单日上限等）每轮恒定，属诊断数据；不单独打，
            // 真正兑换成功时才由下方「金豆芝麻粒换豆🎖️…」报告结果
            if (!pageOpened || beanReward <= 0 || minExchangeAmount <= 0) {
                Log.i(GoldenBeansSupport.TAG, "金豆芝麻粒换豆⏸️服务端资格未满足#跳过");
                return;
            }
            if (available < minExchangeAmount) {
                Log.i(GoldenBeansSupport.TAG, "金豆芝麻粒换豆⏸️可兑换[" + available + "]低于服务端最低["
                        + minExchangeAmount + "]#本轮不换");
                return;
            }

            int exchangeBeanAmount = (int) Math.min(available, Integer.MAX_VALUE);
            GoldenBeansSupport.pause(interval);
            TodayLedger.estimate("芝麻粒换豆请求" + exchangeBeanAmount + "豆；请求量不是实际到账");
            JSONObject exchangeResponse = GoldenBeansSupport.parse(goldenbeansRpcCall.exchangeBeanOf(
                    GoldenBeansEntry.ALCHEMY.bizType, GoldenBeansEntry.ALCHEMY.source, exchangeBeanAmount));
            GoldenBeansResultPolicy.Outcome outcome = GoldenBeansResultPolicy.classify(exchangeResponse);
            if (!GoldenBeansResultPolicy.isSuccessLike(outcome)) {
                TodayLedger.failure("芝麻粒换豆：" + GoldenBeansSupport.describe(exchangeResponse));
                Log.goldenBeans("金豆芝麻粒换豆⚠️失败[" + GoldenBeansSupport.describe(exchangeResponse)
                        + "][" + outcome + "]");
                if (GoldenBeansResultPolicy.shouldStopDay(outcome)) {
                    GoldenBeansSupport.flagToday(FLAG_SESAME_DAY_STOP);
                }
                return;
            }
            int beanDelta = exchangeResponse.optInt("beanDelta", 0);
            if (beanDelta <= 0) {
                Log.goldenBeans("金豆芝麻粒换豆⚠️响应缺少有效到账信息#不记录额度");
                return;
            }
            // 豆已换出：先记当日额度再回查。原先放在回查之后，回查失败即不记额度 → 会重复换豆/超单日上限
            GoldenBeansSupport.setIntFlagToday(FLAG_SESAME_BEAN_AMOUNT, exchangedToday + beanDelta);
            // 兑换改变芝麻粒余额/剩余额度：失效主页与金豆罐
            GoldenBeansSupport.invalidateHome(GoldenBeansEntry.ALCHEMY);
            int sesameCost = exchangeResponse.optInt("manureCost", -1);
            TodayLedger.actual("炼金获得金豆", beanDelta, "豆", "芝麻粒兑换：请求" + exchangeBeanAmount
                    + "豆，实际到账" + beanDelta + "豆，"
                    + (sesameCost >= 0 ? "实耗" + sesameCost + "粒" : "服务端未返回芝麻粒消耗"));
            if (sesameCost >= 0) {
                TodayLedger.actual("兑换消耗芝麻粒", sesameCost, "粒", null);
            }

            GoldenBeansSupport.pause(interval);
            JSONObject syncResponse = GoldenBeansSupport.parse(goldenbeansRpcCall.pullOf(
                    GoldenBeansEntry.ALCHEMY.bizType, GoldenBeansEntry.ALCHEMY.source,
                    "JAR_INFO", "EXCHANGE_MANURE", "TASK_LIST"));
            if (!GoldenBeansSupport.ok(syncResponse)) {
                Log.goldenBeans("金豆芝麻粒换豆⚠️回查失败[" + GoldenBeansSupport.describe(syncResponse) + "]");
                return;
            }
            JSONObject afterInfo = syncResponse.optJSONObject("manureExchangeInfo");
            if (afterInfo != null && afterInfo.has("currentManure")) {
                TodayLedger.snapshot("炼金芝麻粒余额", afterInfo.optInt("currentManure") + "粒");
            }
            Log.goldenBeans("金豆芝麻粒换豆🌾请求[" + exchangeBeanAmount + "]消耗["
                    + exchangeResponse.optInt("manureCost", -1) + "芝麻粒]#获得[" + beanDelta + "豆]"
                    + "剩余芝麻粒["
                    + (afterInfo != null ? afterInfo.optInt("currentManure", -1) : -1) + "]");
        } catch (Throwable th) {
            Log.i(GoldenBeansSupport.TAG, "exchangeSesame err:");
            Log.printStackTrace(GoldenBeansSupport.TAG, th);
        }
    }
}
