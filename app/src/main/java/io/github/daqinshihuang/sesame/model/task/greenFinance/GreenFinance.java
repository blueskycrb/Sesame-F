package io.github.daqinshihuang.sesame.model.task.greenFinance;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import io.github.daqinshihuang.sesame.data.ModelFields;
import io.github.daqinshihuang.sesame.data.ModelGroup;
import io.github.daqinshihuang.sesame.data.modelFieldExt.BooleanModelField;
import io.github.daqinshihuang.sesame.data.task.ModelTask;
import io.github.daqinshihuang.sesame.model.base.TaskCommon;
import io.github.daqinshihuang.sesame.util.JsonUtil;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.Status;
import io.github.daqinshihuang.sesame.util.TimeUtil;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.TreeMap;

/**
 * @author Constanline
 * @since 2023/09/08
 */
public class GreenFinance extends ModelTask {
    private static final String TAG = GreenFinance.class.getSimpleName();

    /** 金币巡查翻页上限：防服务端恒回 lastPage=false 且游标不前进时死循环 */
    private static final int MAX_STEAL_PAGES = 50;

    /** 到期截止日兜底最大补捐轮数，防接口异常时反复请求。 */
    private static final int MAX_DEADLINE_DONATION_ROUNDS = 3;

    /** 模块级风控标记：命中 1009 后当天不再尝试任何经营动作。 */
    private static final String FLAG_RISK = "greenFinance::risk";

    /** 轮内快照：同一轮内重复读取的首页/签到/打卡/捐助/巡查合并为一次请求。 */
    private final GreenFinanceHomeCache greenCache = new GreenFinanceHomeCache();

    /** 读取当日标记：tag 自动加北京业务日后缀（次日北京 0 点自然失效）。 */
    private static boolean hasFlag(String tag) {
        return Status.hasFlagToday(GreenFinanceClock.dayScoped(tag, System.currentTimeMillis()));
    }

    /** 写入当日标记：tag 自动加北京业务日后缀。 */
    private static void flagDay(String tag) {
        Status.flagToday(GreenFinanceClock.dayScoped(tag, System.currentTimeMillis()));
    }

    /** 步骤入口检查闸门是否已熔断；已熔断记录阶段并让本轮提前收尾。 */
    private static boolean checkStopped(String stage) {
        if (!GreenFinanceRequestGate.isStopped()) {
            return false;
        }
        Log.record("绿色经营⏹️[" + stage + "]请求已熔断提前结束：" + GreenFinanceRequestGate.stopDetail());
        return true;
    }

    /** 读取本周标记：tag 自动加北京业务周（ISO 周，带周年份）后缀。 */
    private static boolean hasWeekFlag(String tag) {
        return Status.hasFlagToday(GreenFinanceClock.weekScoped(tag, System.currentTimeMillis()));
    }

    /** 写入本周标记：tag 自动加北京业务周后缀。 */
    private static void flagWeek(String tag) {
        Status.flagToday(GreenFinanceClock.weekScoped(tag, System.currentTimeMillis()));
    }

    /** 风控命中：上报模块风控并写当日标记，本轮/当日不再继续。 */
    private static void noteRisk() {
        TaskCommon.noteRiskControl(TAG);
        flagDay(FLAG_RISK);
    }

    /** 结果失败处置：风控上报 + 停当日，上限类停当日，其余只记日志。 */
    private static void onFailure(GreenFinanceResultPolicy.Outcome outcome, String dayFlag) {
        if (outcome == GreenFinanceResultPolicy.Outcome.RISK_CONTROL) {
            noteRisk();
        } else if (GreenFinanceResultPolicy.shouldStopDay(outcome) && dayFlag != null) {
            flagDay(dayFlag);
        }
    }

    private BooleanModelField greenFinanceLsxd;
    private BooleanModelField greenFinanceLsbg;
    private BooleanModelField greenFinanceLscg;
    private BooleanModelField greenFinanceLswl;
    private BooleanModelField greenFinanceWdxd;
    private BooleanModelField greenFinanceDonation;
    /**
     * 是否收取好友金币
     */
    private BooleanModelField greenFinancePointFriend;

    @Override
    public String getName() {
        return "经营";
    }

    @Override
    public ModelGroup getGroup() {
        return ModelGroup.GREEN_FINANCE;
    }

    @Override
    public ModelFields getFields() {
        ModelFields modelFields = new ModelFields();
        modelFields.addField(greenFinanceLsxd = new BooleanModelField("greenFinanceLsxd", "打卡 | 绿色行动", false));
        modelFields.addField(greenFinanceLscg = new BooleanModelField("greenFinanceLscg", "打卡 | 绿色采购", false));
        modelFields.addField(greenFinanceLsbg = new BooleanModelField("greenFinanceLsbg", "打卡 | 绿色办公", false));
        modelFields.addField(greenFinanceWdxd = new BooleanModelField("greenFinanceWdxd", "打卡 | 绿色销售", false));
        modelFields.addField(greenFinanceLswl = new BooleanModelField("greenFinanceLswl", "打卡 | 绿色物流", false));
        modelFields.addField(greenFinancePointFriend = new BooleanModelField("greenFinancePointFriend", "收取 | 好友金币", false));
        modelFields.addField(greenFinanceDonation = new BooleanModelField("greenFinanceDonation", "捐助 | 快过期金币", false));
        return modelFields;
    }

    @Override
    public Boolean check() {
        if (TaskCommon.IS_ENERGY_TIME) {
            Log.i("任务暂停⏸️绿色经营:当前为仅收能量时间");
            return false;
        }
        return true;
    }

    @Override
    public void  run() {
        // 每轮重置请求闸门（节拍/同 key 计数/熔断）并对齐当日预算
        GreenFinanceRequestGate.beginRound();
        // 跨轮清空快照：上一轮读到的首页/签到/打卡内容已可能被写操作改变
        greenCache.invalidateAll();
        // 当日已命中风控/上限：整块经营动作停手，不再重复撞
        if (hasFlag(FLAG_RISK)) {
            Log.i(TAG, "今日已命中风控或上限，跳过经营动作");
            return;
        }
        String s = cachedIndex(System.currentTimeMillis());
        try {
            JSONObject jo = new JSONObject(s);
            GreenFinanceResultPolicy.Outcome indexOutcome = GreenFinanceResultPolicy.classify(jo);
            if (!GreenFinanceResultPolicy.isSuccessLike(indexOutcome)) {
                onFailure(indexOutcome, FLAG_RISK);
                Log.i(TAG, GreenFinanceResultPolicy.descOf(jo));
                return;
            }
            JSONObject result = jo.optJSONObject("result");
            if (result == null) {
                Log.i(TAG + ".index", "响应缺少 result");
                return;
            }
            if (!result.optBoolean("greenFinanceSigned", false)) {
                Log.i("绿色经营📊未开通");
                return;
            }
            // 缺字段只跳过收集:这里抛出去会把下面的签到/打卡/捐助一起跳过
            JSONObject mcaGreenLeafResult = result.optJSONObject("mcaGreenLeafResult");
            JSONArray greenLeafList = mcaGreenLeafResult == null ? null : mcaGreenLeafResult.optJSONArray("greenLeafList");
            if (greenLeafList != null) {
                // 同 code 的叶子合并成一批收取;code 变化时先提交上一批,再开始新的一批
                JSONArray bsnIds = new JSONArray();
                String currentCode = null;
                for (int i = 0; i < greenLeafList.length(); i++) {
                    if (GreenFinanceRequestGate.isStopped()) {
                        break;
                    }
                    JSONObject greenLeaf = greenLeafList.optJSONObject(i);
                    if (greenLeaf == null) {
                        continue;
                    }
                    String code = greenLeaf.optString("code", "");
                    if (!code.equals(currentCode)) {
                        if (bsnIds.length() > 0) {
                            batchSelfCollect(bsnIds);
                        }
                        bsnIds = new JSONArray();
                        currentCode = code;
                    }
                    String bsnId = greenLeaf.optString("bsnId", "");
                    if (!bsnId.isEmpty()) {
                        bsnIds.put(bsnId);
                    }
                }
                if (bsnIds.length() > 0) {
                    batchSelfCollect(bsnIds);
                }
            }
        } catch (Throwable th) {
            Log.err(TAG, "index err:", th);
        }

        if (checkStopped("首页与收集")) {
            return;
        }
        signIn("PLAY102632271");
        if (checkStopped("签到")) {
            return;
        }
//            signIn("PLAY102932217");
        signIn("PLAY102232206");
        if (checkStopped("签到")) {
            return;
        }

        if(TimeUtil.isNowAfterOrCompareTimeStr("0836")) {
            //执行打卡
            behaviorTick();
            if (checkStopped("行为打卡")) {
                return;
            }
            //收好友金币
            batchStealFriend();
            if (checkStopped("好友金币巡查")) {
                return;
            }
        }
        //捐助
        donation();
        if (checkStopped("公益捐助")) {
            return;
        }
        //评级奖品（CP14664674 已结束，暂时注释）
        //绿色经营
        GreenFinanceRpcCall.doTask("AP13159535", TAG, "绿色经营📊");
        if (checkStopped("推广任务")) {
            return;
        }
        GreenFinanceRequestGate.pause(500);
    }

    /**
     * 批量收取
     *
     * @param bsnIds Ids
     */
    private void batchSelfCollect(final JSONArray bsnIds) {
        if (GreenFinanceRequestGate.isStopped()) {
            return;
        }
        String s = GreenFinanceRpcCall.batchSelfCollect(bsnIds);
        try {
            JSONObject joSelfCollect = new JSONObject(s);
            GreenFinanceResultPolicy.Outcome collectOutcome = GreenFinanceResultPolicy.classify(joSelfCollect);
            if (GreenFinanceResultPolicy.isSuccessLike(collectOutcome)) {
                JSONObject collectResult = joSelfCollect.optJSONObject("result");
                int totalCollectPoint = collectResult == null ? 0 : collectResult.optInt("totalCollectPoint", 0);
                Log.other("绿色经营📊[收集]#获得" + totalCollectPoint);
            } else {
                onFailure(collectOutcome, null);
                Log.i(TAG + ".batchSelfCollect", GreenFinanceResultPolicy.descOf(joSelfCollect));
            }
        } catch (Throwable th) {
            Log.err(TAG, "batchSelfCollect err:", th);
        }
    }

    /**
     * 签到
     *
     * @param sceneId sceneId
     */
    private void signIn(final String sceneId) {
        if (GreenFinanceRequestGate.isStopped()) {
            return;
        }
        String signFlag = "greenFinance::signIn::" + sceneId;
        if (hasFlag(signFlag)) {
            return;
        }
        try {
            String s = cachedSignInQuery(sceneId, System.currentTimeMillis(), false);
            JSONObject jo = new JSONObject(s);
            GreenFinanceResultPolicy.Outcome queryOutcome = GreenFinanceResultPolicy.classify(jo);
            if (!GreenFinanceResultPolicy.isSuccessLike(queryOutcome)) {
                // 「[20000701]规则检查失败」是场景级终态（当日不开放/账户不满足条件），
                // 继续每轮查询没有意义；文案也避开「失败」，免得运行日志整片飘红
                if (queryOutcome == GreenFinanceResultPolicy.Outcome.TERMINAL
                        && GreenFinanceResultPolicy.isRuleCheckFailed(jo)) {
                    flagDay(signFlag);
                    Log.i(TAG + ".signIn.signInQuery", "签到跳过#规则校验未通过（今日不再尝试）");
                    return;
                }
                onFailure(queryOutcome, signFlag);
                Log.i(TAG + ".signIn.signInQuery", GreenFinanceResultPolicy.descOf(jo));
                return;
            }
            JSONObject result = jo.optJSONObject("result");
            if (result != null && result.optBoolean("isTodaySignin", false)) {
                // 服务端回读确认今日已签：落当日标记，之后不再查询/提交
                flagDay(signFlag);
                return;
            }
            s = GreenFinanceRpcCall.signInTrigger(sceneId);
            GreenFinanceRequestGate.pause(300);
            jo = new JSONObject(s);
            GreenFinanceResultPolicy.Outcome triggerOutcome = GreenFinanceResultPolicy.classify(jo);
            if (GreenFinanceResultPolicy.isSuccessLike(triggerOutcome)) {
                Log.other("绿色经营📊签到成功");
                // 只认回读结果，不认「我发过 trigger」
                JSONObject verify = new JSONObject(cachedSignInQuery(sceneId, System.currentTimeMillis(), true));
                JSONObject verifyResult = verify.optJSONObject("result");
                if (GreenFinanceResultPolicy.isSuccessLike(GreenFinanceResultPolicy.classify(verify))
                        && verifyResult != null && verifyResult.optBoolean("isTodaySignin", false)) {
                    flagDay(signFlag);
                }
            } else {
                onFailure(triggerOutcome, signFlag);
                Log.i(TAG + ".signIn.signInTrigger", GreenFinanceResultPolicy.descOf(jo));
            }
        } catch (Throwable th) {
            Log.err(TAG, "signIn err:", th);
        }
    }

    /**
     * 打卡
     */
    private void behaviorTick() {
        if (checkStopped("行为打卡")) {
            return;
        }
        //绿色行动
        if (greenFinanceLsxd.getValue() && !hasFlag("greenFinance::tick::lsxd")) {
            GreenFinanceRequestGate.pause(1000);
            doTick("lsxd");
            GreenFinanceRequestGate.pause(1500);
        }
        //绿色采购
        if (greenFinanceLscg.getValue() && !hasFlag("greenFinance::tick::lscg")) {
            GreenFinanceRequestGate.pause(1000);
            doTick("lscg");
            GreenFinanceRequestGate.pause(1500);
        }
        //绿色物流
        if (greenFinanceLswl.getValue() && !hasFlag("greenFinance::tick::lswl")) {
            GreenFinanceRequestGate.pause(1000);
            doTick("lswl");
            GreenFinanceRequestGate.pause(1500);
        }
        //绿色办公
        if (greenFinanceLsbg.getValue() && !hasFlag("greenFinance::tick::lsbg")) {
            GreenFinanceRequestGate.pause(1000);
            doTick("lsbg");
            GreenFinanceRequestGate.pause(1500);
        }
        //绿色销售
        if (greenFinanceWdxd.getValue() && !hasFlag("greenFinance::tick::wdxd")) {
            GreenFinanceRequestGate.pause(1000);
            doTick("wdxd");
            GreenFinanceRequestGate.pause(1500);
        }
    }

    /**
     * 打卡绿色行为
     *
     * @param type 打开类型
     */
    private void doTick(final String type) {
        if (GreenFinanceRequestGate.isStopped()) {
            return;
        }
        String tickFlag = "greenFinance::tick::" + type;
        if (hasFlag(tickFlag)) {
            return;
        }
        try {
            String str = cachedTick(type, System.currentTimeMillis(), false);
            JSONObject jsonObject = new JSONObject(str);
            GreenFinanceResultPolicy.Outcome tickQueryOutcome = GreenFinanceResultPolicy.classify(jsonObject);
            if (!GreenFinanceResultPolicy.isSuccessLike(tickQueryOutcome)) {
                onFailure(tickQueryOutcome, tickFlag);
                Log.i(TAG + ".doTick.queryUserTickItem", GreenFinanceResultPolicy.descOf(jsonObject));
                return;
            }
            JSONArray jsonArray = jsonObject.optJSONArray("result");
            Set<String> handledCodes = new HashSet<>();
            for (int i = 0; jsonArray != null && i < jsonArray.length(); i++) {
                if (GreenFinanceRequestGate.isStopped()) {
                    break;
                }
                JSONObject item = jsonArray.optJSONObject(i);
                if (item == null || "Y".equals(item.optString("status"))) {
                    continue;
                }
                String behaviorCode = item.optString("behaviorCode", "");
                if (behaviorCode.isEmpty() || !handledCodes.add(behaviorCode)) {
                    continue;
                }
                String title = item.optString("title", "行为");
                str = GreenFinanceRpcCall.submitTick(type, behaviorCode);
                GreenFinanceRequestGate.pause(1500);
                JSONObject object = new JSONObject(str);
                GreenFinanceResultPolicy.Outcome submitOutcome = GreenFinanceResultPolicy.classify(object);
                if (!GreenFinanceResultPolicy.isSuccessLike(submitOutcome)
                        || !String.valueOf(true).equals(JsonUtil.getValueByPath(object, "result.result"))) {
                    onFailure(submitOutcome, tickFlag);
                    Log.other("绿色经营📊[" + title + "]打卡失败");
                    break;
                }
                Log.other("绿色经营📊[" + title + "]打卡成功");
            }
            // 回读确认：服务端返回的行为项全部为 Y（今日已打卡）才落当日标记
            JSONObject verified = new JSONObject(cachedTick(type, System.currentTimeMillis(), true));
            if (GreenFinanceResultPolicy.isSuccessLike(GreenFinanceResultPolicy.classify(verified))) {
                JSONArray verifiedArray = verified.optJSONArray("result");
                if (verifiedArray != null && verifiedArray.length() > 0) {
                    boolean allTicked = true;
                    for (int i = 0; i < verifiedArray.length(); i++) {
                        if (GreenFinanceRequestGate.isStopped()) {
                            return;
                        }
                        JSONObject item = verifiedArray.optJSONObject(i);
                        if (item == null || !"Y".equals(item.optString("status"))) {
                            allTicked = false;
                            break;
                        }
                    }
                    if (allTicked) {
                        flagDay(tickFlag);
                        Log.other("绿色经营📊[行为打卡:" + type + "]今日全部完成");
                    }
                }
            }
        } catch (Throwable th) {
            Log.err(TAG, "doTick err:", th);
        }
    }

    /**
     * 捐助
     */
    private void donation() {
        if (GreenFinanceRequestGate.isStopped()) {
            return;
        }
        if (!greenFinanceDonation.getValue()) {
            return;
        }
        if (hasFlag("greenFinance::donation")) {
            return;
        }
        try {
            long now = System.currentTimeMillis();
            Double amount = readExpireAmount(cachedExpirePoint(now, false), "queryExpireMcaPoint");
            if (amount == null) {
                return;
            }
            if (amount <= 0) {
                // 服务端回读：已无过期金币可捐 → 落当日标记，后续运行不再查询
                flagDay("greenFinance::donation");
                return;
            }
            // 日常仍只处理未来 1 天内过期的金币
            Log.i("绿色经营📊1天内过期的金币[" + amount + "]");
            if (!donateExpiring(amount)) {
                return;
            }
            Double remaining = readExpireAmount(cachedExpirePoint(now, true), "queryExpireMcaPoint");
            if (remaining == null) {
                return;
            }
            if (remaining <= 0) {
                flagDay("greenFinance::donation");
                Log.other("绿色经营📊今日捐助完成#过期金币已清零");
                return;
            }

            // 兜底只针对「今天结束前也会到期」的金币；只是明天才到期时不追加请求。
            GreenFinanceRequestGate.pause(300);
            Double expiringToday = readExpireAmount(
                    GreenFinanceRpcCall.queryExpireMcaPointAt(GreenFinanceClock.endOfDay(now)),
                    "queryExpireMcaPoint.deadline");
            if (expiringToday == null || expiringToday <= 0) {
                return;
            }
            for (int round = 0; round < MAX_DEADLINE_DONATION_ROUNDS && remaining > 0; round++) {
                if (GreenFinanceRequestGate.isStopped()) {
                    return;
                }
                Log.i("绿色经营📊到期截止日仍有[" + remaining + "]金币，执行兜底捐助");
                if (!donateExpiring(remaining)) {
                    return;
                }
                Double latest = readExpireAmount(cachedExpirePoint(System.currentTimeMillis(), true),
                        "queryExpireMcaPoint.deadline");
                if (latest == null) {
                    return;
                }
                if (latest >= remaining) {
                    Log.i("绿色经营📊到期兜底后仍有[" + latest + "]金币，请检查可捐助项目");
                    return;
                }
                remaining = latest;
            }
            if (remaining <= 0) {
                flagDay("greenFinance::donation");
                Log.other("绿色经营📊到期兜底完成#快过期金币已清零");
            } else {
                Log.i("绿色经营📊到期兜底后仍有[" + remaining + "]金币，请检查可捐助项目");
            }
        } catch (Throwable th) {
            Log.err(TAG, "donation err:", th);
        }
    }

    /** 读取快过期金币数量；请求失败或响应缺少有效数量时返回 null。 */
    private Double readExpireAmount(String str, String stage) throws JSONException {
        JSONObject jsonObject = new JSONObject(str);
        GreenFinanceResultPolicy.Outcome outcome = GreenFinanceResultPolicy.classify(jsonObject);
        if (!GreenFinanceResultPolicy.isSuccessLike(outcome)) {
            onFailure(outcome, "greenFinance::donation");
            Log.i(TAG + ".donation." + stage, GreenFinanceResultPolicy.descOf(jsonObject));
            return null;
        }
        String strAmount = JsonUtil.getValueByPath(jsonObject, "result.expirePoint.amount");
        if (strAmount.isEmpty() || !strAmount.matches("-?\\d+(\\.\\d+)?")) {
            return null;
        }
        return Double.parseDouble(strAmount);
    }

    /** 按现有项目分配规则捐出一批快过期金币，全部请求成功才返回 true。 */
    private boolean donateExpiring(double amount) throws JSONException {
        String str = cachedDonationProjects(System.currentTimeMillis(), false);
        GreenFinanceRequestGate.pause(300);
        JSONObject jsonObject = new JSONObject(str);
        GreenFinanceResultPolicy.Outcome projectOutcome = GreenFinanceResultPolicy.classify(jsonObject);
        if (!GreenFinanceResultPolicy.isSuccessLike(projectOutcome)) {
            onFailure(projectOutcome, "greenFinance::donation");
            Log.i(TAG + ".donation.queryAllDonationProjectNew", GreenFinanceResultPolicy.descOf(jsonObject));
            return false;
        }
        JSONArray result = jsonObject.optJSONArray("result");
        TreeMap<String, String> dicId = new TreeMap<>();
        for (int i = 0; result != null && i < result.length(); i++) {
            if (GreenFinanceRequestGate.isStopped()) {
                return false;
            }
            JSONObject projectJo = (JSONObject) JsonUtil.getValueByPathObject(result.optJSONObject(i),
                    "mcaDonationProjectResult.[0]");
            if (projectJo == null) {
                continue;
            }
            String pId = projectJo.optString("projectId");
            if (!pId.isEmpty()) {
                dicId.put(pId, projectJo.optString("projectName"));
            }
        }
        if (dicId.isEmpty()) {
            Log.i(TAG + ".donation", "暂无可捐助项目");
            return false;
        }
        int[] r = calculateDeductions((int) amount, dicId.size());
        ArrayList<String> ids = new ArrayList<>(dicId.keySet());
        String am = "200";
        for (int i = 0; i < r[0]; i++) {
            if (GreenFinanceRequestGate.isStopped()) {
                return false;
            }
            String id = ids.get(i);
            String name = dicId.get(id);
            if (i == r[0] - 1) {
                am = String.valueOf(r[1]);
            }
            str = GreenFinanceRpcCall.donation(id, am);
            GreenFinanceRequestGate.pause(1000);
            JSONObject donaJo = new JSONObject(str);
            GreenFinanceResultPolicy.Outcome donaOutcome = GreenFinanceResultPolicy.classify(donaJo);
            if (!GreenFinanceResultPolicy.isSuccessLike(donaOutcome)) {
                onFailure(donaOutcome, "greenFinance::donation");
                Log.i(TAG + ".donation." + id, GreenFinanceResultPolicy.descOf(donaJo));
                return false;
            }
            Log.other("绿色经营📊成功捐助[" + name + "]" + am + "金币");
        }
        return true;
    }

    /**
     * 评级奖品
     */
    private void prizes() {
        if (GreenFinanceRequestGate.isStopped()) {
            return;
        }
        try {
            // 本周已领过则跳过（北京业务周，跨年不撞号）
            if (hasWeekFlag("greenFinance::prizes")) {
                return;
            }
            String campId = "CP14664674";
            String str = GreenFinanceRpcCall.queryPrizes(campId);
            JSONObject jsonObject = new JSONObject(str);
            GreenFinanceResultPolicy.Outcome prizeOutcome = GreenFinanceResultPolicy.classify(jsonObject);
            if (!GreenFinanceResultPolicy.isSuccessLike(prizeOutcome)) {
                onFailure(prizeOutcome, null);
                Log.i(TAG + ".prizes.queryPrizes", GreenFinanceResultPolicy.descOf(jsonObject));
                return;
            }
            JSONArray prizes = (JSONArray) JsonUtil.getValueByPathObject(jsonObject, "result.prizes");
            if (prizes != null) {
                for (int i = 0; i < prizes.length(); i++) {
                    if (GreenFinanceRequestGate.isStopped()) {
                        break;
                    }
                    jsonObject = prizes.optJSONObject(i);
                    if (jsonObject == null) {
                        continue;
                    }
                    String bizTime = jsonObject.optString("bizTime", "");
                    // 使用 SimpleDateFormat 解析字符串
                    SimpleDateFormat formatter = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ENGLISH);
                    Date dateTime = formatter.parse(bizTime);
                    if (GreenFinanceClock.isSameWeek(dateTime.getTime(), System.currentTimeMillis())) {
                        //本周已完成
                        flagWeek("greenFinance::prizes");
                        return;
                    }
                }
            }
            str = GreenFinanceRpcCall.campTrigger(campId);
            jsonObject = new JSONObject(str);
            GreenFinanceResultPolicy.Outcome triggerOutcome = GreenFinanceResultPolicy.classify(jsonObject);
            if (!GreenFinanceResultPolicy.isSuccessLike(triggerOutcome)) {
                onFailure(triggerOutcome, null);
                Log.i(TAG + ".prizes.campTrigger", GreenFinanceResultPolicy.descOf(jsonObject));
                return;
            }
            JSONObject object = (JSONObject) JsonUtil.getValueByPathObject(jsonObject, "result.prizes.[0]");
            if (object == null) {
                return;
            }
            Log.other("绿色经营🍬评级奖品[" + object.optString("prizeName", "未知奖品") + "]" + object.optString("price", ""));
        } catch (Throwable th) {
            Log.err(TAG, "prizes err:", th);
        }
    }

    /**
     * 收好友金币
     */
    private void batchStealFriend() {
        if (GreenFinanceRequestGate.isStopped()) {
            return;
        }
        try {
            if (hasFlag("greenFinance::pointFriend") || !greenFinancePointFriend.getValue()) {
                return;
            }
            int n = 0;
            int page = 0;
            Set<String> handledFriends = new HashSet<>();
            while (true) {
                if (GreenFinanceRequestGate.isStopped()) {
                    break;
                }
                // 服务端恒回 lastPage=false 且游标不前进时，这里会一直翻同一页
                if (++page > MAX_STEAL_PAGES) {
                    Log.i(TAG, "金币巡查翻页超过上限，本轮停止");
                    break;
                }
                try {
                    String str = cachedRanking(n, System.currentTimeMillis());
                    GreenFinanceRequestGate.pause(1500);
                    JSONObject jsonObject = new JSONObject(str);
                    GreenFinanceResultPolicy.Outcome pageOutcome = GreenFinanceResultPolicy.classify(jsonObject);
                    if (!GreenFinanceResultPolicy.isSuccessLike(pageOutcome)) {
                        onFailure(pageOutcome, "greenFinance::pointFriend");
                        Log.other("绿色经营🙋[金币巡查]#失败");
                        break;
                    }
                    JSONObject result = jsonObject.optJSONObject("result");
                    if (result == null) {
                        break;
                    }
                    // 先收完当前页再判断 lastPage：最后一页同样有可收金币，提前返回会漏收
                    boolean lastPage = result.optBoolean("lastPage", false);
                    JSONArray list = result.optJSONArray("rankingList");
                    for (int i = 0; list != null && i < list.length(); i++) {
                        if (GreenFinanceRequestGate.isStopped()) {
                            return;
                        }
                        JSONObject object = list.optJSONObject(i);
                        if (object == null || !object.optBoolean("collectFlag", false)) {
                            continue;
                        }
                        String friendId = object.optString("uid", "");
                        if (friendId.isEmpty() || !handledFriends.add(friendId)) {
                            continue;
                        }
                        str = cachedGuestPoints(friendId, System.currentTimeMillis());
                        GreenFinanceRequestGate.pause(1000);
                        jsonObject = new JSONObject(str);
                        GreenFinanceResultPolicy.Outcome friendOutcome = GreenFinanceResultPolicy.classify(jsonObject);
                        if (!GreenFinanceResultPolicy.isSuccessLike(friendOutcome)) {
                            if (GreenFinanceResultPolicy.shouldStopLoop(friendOutcome)) {
                                onFailure(friendOutcome, "greenFinance::pointFriend");
                                return;
                            }
                            Log.i(TAG + ".batchStealFriend.queryGuestIndexPoints", GreenFinanceResultPolicy.descOf(jsonObject));
                            continue;
                        }
                        JSONArray points = (JSONArray) JsonUtil.getValueByPathObject(jsonObject, "result.pointDetailList");
                        if (points == null) {
                            continue;
                        }
                        JSONArray jsonArray = new JSONArray();
                        for (int j = 0; j < points.length(); j++) {
                            if (GreenFinanceRequestGate.isStopped()) {
                                return;
                            }
                            JSONObject point = points.optJSONObject(j);
                            if (point == null || point.optBoolean("collectFlag", false)) {
                                continue;
                            }
                            String bsnId = point.optString("bsnId", "");
                            if (!bsnId.isEmpty()) {
                                jsonArray.put(bsnId);
                            }
                        }
                        if (jsonArray.length() == 0) {
                            continue;
                        }
                        str = GreenFinanceRpcCall.batchSteal(jsonArray, friendId);
                        GreenFinanceRequestGate.pause(1000);
                        jsonObject = new JSONObject(str);
                        GreenFinanceResultPolicy.Outcome stealOutcome = GreenFinanceResultPolicy.classify(jsonObject);
                        if (!GreenFinanceResultPolicy.isSuccessLike(stealOutcome)) {
                            if (GreenFinanceResultPolicy.shouldStopLoop(stealOutcome)) {
                                onFailure(stealOutcome, "greenFinance::pointFriend");
                                return;
                            }
                            Log.i(TAG + ".batchStealFriend.batchSteal", GreenFinanceResultPolicy.descOf(jsonObject));
                            continue;
                        }
                        // 收取成功后好友积分与排行页内容已变，失效快照
                        greenCache.invalidatePrefix(GreenFinanceHomeCache.PREFIX_FRIEND);
                        greenCache.invalidatePrefix(GreenFinanceHomeCache.PREFIX_RANKING);
                        Log.other("绿色经营🤩收[" + object.optString("nickName") + "]" +
                                JsonUtil.getValueByPath(jsonObject, "result.totalCollectPoint") + "金币");
                    }
                    if (lastPage) {
                        Log.other("绿色经营🙋[金币巡查]#完成");
                        flagDay("greenFinance::pointFriend");
                        return;
                    }
                    // 游标不前进会永远翻同一页，这种情况直接结束本轮
                    int nextStartIndex = result.optInt("nextStartIndex", n);
                    if (nextStartIndex <= n) {
                        Log.i(TAG, "金币巡查翻页游标未前进(" + n + " -> " + nextStartIndex + ")，本轮停止");
                        break;
                    }
                    n = nextStartIndex;
                } catch (Exception e) {
                    Log.printStackTrace(e);
                    break;
                }
            }
        } catch (Throwable th) {
            Log.err(TAG, "batchStealFriend err:", th);
        }
    }

    private String cachedIndex(long now) {
        return greenCache.get(GreenFinanceHomeCache.KEY_INDEX,
                GreenFinanceRpcCall::greenFinanceIndex, now);
    }

    private String cachedSignInQuery(String sceneId, long now, boolean fresh) {
        String key = GreenFinanceHomeCache.PREFIX_SIGN_IN + sceneId;
        if (fresh) {
            greenCache.invalidate(key);
        }
        return greenCache.get(key, () -> GreenFinanceRpcCall.signInQuery(sceneId), now);
    }

    private String cachedTick(String type, long now, boolean fresh) {
        String key = GreenFinanceHomeCache.PREFIX_TICK + type;
        if (fresh) {
            greenCache.invalidate(key);
        }
        return greenCache.get(key, () -> GreenFinanceRpcCall.queryUserTickItem(type), now);
    }

    private String cachedExpirePoint(long now, boolean fresh) {
        if (fresh) {
            greenCache.invalidate(GreenFinanceHomeCache.KEY_EXPIRE);
        }
        return greenCache.get(GreenFinanceHomeCache.KEY_EXPIRE,
                () -> GreenFinanceRpcCall.queryExpireMcaPoint(1), now);
    }

    private String cachedDonationProjects(long now, boolean fresh) {
        if (fresh) {
            greenCache.invalidate(GreenFinanceHomeCache.KEY_DONATION_PROJECTS);
        }
        return greenCache.get(GreenFinanceHomeCache.KEY_DONATION_PROJECTS,
                GreenFinanceRpcCall::queryAllDonationProjectNew, now);
    }

    private String cachedRanking(int startIndex, long now) {
        return greenCache.get(GreenFinanceHomeCache.PREFIX_RANKING + startIndex,
                () -> GreenFinanceRpcCall.queryRankingList(startIndex), now);
    }

    private String cachedGuestPoints(String friendId, long now) {
        return greenCache.get(GreenFinanceHomeCache.PREFIX_FRIEND + friendId,
                () -> GreenFinanceRpcCall.queryGuestIndexPoints(friendId), now);
    }

    /**
     * 计算次数和金额
     *
     * @param amount        最小金额
     * @param maxDeductions 最大次数
     * @return [次数，最后一次的金额]
     */
    private int[] calculateDeductions(int amount, int maxDeductions) {
        if (amount < 200) {
            // 小于 200 时特殊处理
            return new int[]{1, 200};
        }
        // 实际扣款次数，不能超过最大次数
        int actualDeductions = Math.min(maxDeductions, (int) Math.ceil((double) (amount) / 200));
        // 剩余金额
        int remainingAmount = amount - actualDeductions * 200;
        // 调整剩余金额为 100 的倍数，且不小于 200
        if (remainingAmount % 100 != 0) {
            // 向上取整到最近的 100 倍数
            remainingAmount = ((remainingAmount + 99) / 100) * 100;
        }
        if (remainingAmount < 200) {
            remainingAmount = 200;
        }
        // 如果调整后的剩余金额需要扣除更多次数，则调整实际扣款次数
        if (remainingAmount < amount - actualDeductions * 200) {
            actualDeductions = (amount - remainingAmount) / 200;
        }
        return new int[]{actualDeductions, remainingAmount};
    }
}