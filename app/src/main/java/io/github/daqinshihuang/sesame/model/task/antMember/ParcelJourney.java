package io.github.daqinshihuang.sesame.model.task.antMember;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Set;

import io.github.daqinshihuang.sesame.data.ModelFields;
import io.github.daqinshihuang.sesame.data.ModelGroup;
import io.github.daqinshihuang.sesame.data.RuntimeInfo;
import io.github.daqinshihuang.sesame.data.modelFieldExt.BooleanModelField;
import io.github.daqinshihuang.sesame.data.task.ModelTask;
import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.Status;
import io.github.daqinshihuang.sesame.util.TimeUtil;
import io.github.daqinshihuang.sesame.util.idMap.UserIdMap;
import io.github.daqinshihuang.sesame.util.JsonUtil;

/**
 * 包裹游历（我的快递 → 包裹游历）自动化。
 * <p>
 * 2026-11-17 真机抓包得到的三类动作，这里实现了其中两个：
 * 1) {@code alipay.mobile.logisticsinteraction.game.parcelMap.receiveAllRewards}
 *    —— 一键领完全部包裹奖励，body 为空对象；
 * 2) {@code alipay.promoprod.task.listQuery} + {@code alipay.promoprod.applet.trigger}
 *    —— 「攒芝麻粒」任务：报名(signup) + 发奖(send) 两段式，奖励当场到账
 *    （抓到的即时发奖标志：{@code TASK_MORPHO_DETAIL.immediateClaim=true}），
 *    实测完全不需要真的去逛。
 * <p>
 * 3) {@code alipay.mobile.logisticsinteraction.game.parcelMap.queryTaskRewards}
 *    + {@code alipay.mobile.logisticsinteraction.account.queryPointAccount}
 *    —— 查询待领裹力橙与账户余额，用于核对实得数量、补领重试。
 * <p>
 * 4) 连续向前冲（棋盘格）：{@code board.list} 发现可报名棋盘组 →
 *    {@code board.signup} 报名 → {@code board.queryLatest} 取 orderId →
 *    {@code board.roll}（一次掷 rollTimesMax 次骰子，走格拿碎片/裹力橙/道具）→
 *    进度 100% 后 {@code board.grant} 领取主奖励（0.2 元红包）。
 *    掷出的碎片与裹力橙进入 parcelMap，棋局结束后再一键领取一次。
 */
public class ParcelJourney extends ModelTask {

    private static final String TAG = "ParcelJourney";

    /** 抓包得到的任务中心串（listQuery / trigger 都要求带），按用户维度固定 */
    private static final String TASK_CEN_INFO = "MZVPQ0DScvD6NjaPJzk8iE31OtnKddQY";

    private static final String RPC_RECEIVE_ALL = "alipay.mobile.logisticsinteraction.game.parcelMap.receiveAllRewards";
    private static final String RPC_QUERY_TASK_REWARDS = "alipay.mobile.logisticsinteraction.game.parcelMap.queryTaskRewards";
    private static final String RPC_QUERY_POINT_ACCOUNT = "alipay.mobile.logisticsinteraction.account.queryPointAccount";
    private static final String RPC_LIST = "alipay.promoprod.task.listQuery";
    private static final String RPC_TRIGGER = "alipay.promoprod.applet.trigger";

    private static final String RPC_BOARD_LIST = "alipay.mobile.logisticsinteraction.game.board.list";
    private static final String RPC_BOARD_QUERY_LATEST = "alipay.mobile.logisticsinteraction.game.board.queryLatest";
    private static final String RPC_BOARD_SIGNUP = "alipay.mobile.logisticsinteraction.game.board.signup";
    private static final String RPC_BOARD_ROLL = "alipay.mobile.logisticsinteraction.game.board.roll";
    private static final String RPC_BOARD_GRANT = "alipay.mobile.logisticsinteraction.game.board.grant";

    private static final String FLAG_DONE = "ParcelJourney::done";

    /**
     * 包裹游历请求闸门：独立 ModelTask（非会员主轮），共享会员每日预算；
     * 节拍 700ms + 0~350ms 抖动，单轮 90 次、24 轮；棋盘/查询类 key 放宽尝试上限，
     * 风控 / 上限 / 繁忙 / 终态 / 连续 3 次失败即熔断并退出循环。
     */
    private static final MemberRequestGate GATE = new MemberRequestGate("parcelJourney",
            new MemberActionPacer(90, 700L, 350L, 3), new MemberLoopGuard(90, 24, 3, 3, 3),
            BaseAntMember::consumeBudget);

    /** 各 RPC 的轮内尝试上限：棋盘状态/掷骰循环轮数较多，批量任务触发放宽。 */
    private static int maxAttemptsFor(String method) {
        if (RPC_BOARD_QUERY_LATEST.equals(method) || RPC_BOARD_ROLL.equals(method)) {
            return 24;
        }
        if (RPC_TRIGGER.equals(method)) {
            return 40;
        }
        if (RPC_QUERY_TASK_REWARDS.equals(method)) {
            return 10;
        }
        return 6;
    }

    /** 方法所属预算分类：只读查询 vs 写动作。 */
    private static String categoryOf(String method) {
        if (RPC_QUERY_TASK_REWARDS.equals(method) || RPC_QUERY_POINT_ACCOUNT.equals(method)
                || RPC_BOARD_QUERY_LATEST.equals(method) || RPC_BOARD_LIST.equals(method)
                || RPC_LIST.equals(method)) {
            return MemberActionBudget.CAT_PARCEL_QUERY;
        }
        return MemberActionBudget.CAT_PARCEL_ACTION;
    }

    private BooleanModelField parcelJourney;

    /** 做完任务后等待服务端将「非直塞」裹力橙异步落入 parcelMap 待领池的间隔（业务落账等待，非请求节拍） */
    private static final long REWARD_SETTLE_WAIT = 1500L;

    /** 信息记录（info 日志）快照：每轮只输出一行，实例字段避免并发串写。 */
    private static final String INFO_KEY = "ParcelJourney::info";
    private int infoScanned;
    private int infoFinished;
    private int infoCanAccess;
    private int infoNeedSignUp;
    private int infoDirect;
    private int infoAttempted;
    private int infoDone;
    private int infoBeans;
    private boolean listQueryOk;


    @Override
    public String getName() {
        return "包裹游历";
    }

    @Override
    public ModelGroup getGroup() {
        return ModelGroup.OTHER;
    }

    @Override
    public ModelFields getFields() {
        ModelFields modelFields = new ModelFields();
        modelFields.addField(parcelJourney = new BooleanModelField(
                "parcelJourney", "我的快递 | 包裹游历裹粒橙", false));
        return modelFields;
    }

    @Override
    public Boolean check() {
        return parcelJourney.getValue();
    }

    @Override
    public void run() {
        runInternal();
    }

    private void runInternal() {
        GATE.beginRound();
        try {
            if (Status.hasFlagToday(FLAG_DONE)) {
                Log.i("包裹游历📦[今日已处理，跳过]");
                String info = RuntimeInfo.getInstance().getString(INFO_KEY);
                // 回放的是今天早些时候那一轮的结论，必须标「上次」，否则紧跟着「本轮无操作」会读成前后矛盾
                Log.info(info.isEmpty()
                        ? "包裹游历📦[" + UserIdMap.getShowName(UserIdMap.getCurrentUid()) + "]今日已处理;"
                        : "包裹游历📦[上次]" + info);
                return;
            }
            Log.i("包裹游历📦执行开始");
            infoScanned = 0;
            infoFinished = 0;
            infoCanAccess = 0;
            infoNeedSignUp = 0;
            infoDirect = 0;
            infoAttempted = 0;
            infoDone = 0;
            infoBeans = 0;
            listQueryOk = false;
            int balanceBefore = queryPointBalance();
            // 先完成任务（奖品为「非直塞-裹力橙，needClaim=是」，完成后进入 parcelMap 待领池），
            // 再统一调 receiveAllRewards 一次性把包裹奖励与本次新产出的裹力橙全部领走。
            boolean promo = doPromoTasks();
            boolean receive = claimAllRewardsAfterTasks(promo);
            // 连续向前冲（棋盘格）：报名棋盘组 → 掷骰子走格 → 进度 100% 后领主奖励；
            // 掷出的碎片/裹力橙落在 parcelMap，棋局结束后再一键领取一次。
            boolean boardRolled = doBoardGame();
            if (boardRolled) {
                claimAllRewardsAfterTasks(false);
            }
            int remainingPending = queryPendingTaskRewardAmount();
            int balanceAfter = queryPointBalance();
            int actualGain = (balanceBefore >= 0 && balanceAfter >= balanceBefore)
                    ? (balanceAfter - balanceBefore) : -1;
            if (actualGain > 0) {
                Log.other("包裹游历📦[裹力橙到账]#实得[" + actualGain + "裹力橙] 当前余额[" + balanceAfter + "]");
            }
            // 仅当任务查询成功、一键领取成功且无残余待领裹力橙时打当日标记；否则允许下轮自动补领
            if (listQueryOk && receive && remainingPending <= 0) {
                Status.flagToday(FLAG_DONE);
            }
            Log.i("包裹游历📦执行结束" + (receive || promo ? "" : "（本轮无可领取）")
                    + (actualGain > 0 ? " 实收裹力橙+" + actualGain : "")
                    + (balanceAfter >= 0 ? " 余额=" + balanceAfter : "")
                    + (remainingPending > 0 ? " 仍有待领=" + remainingPending : ""));
            // 信息记录跟随独立模型的「包裹游历」开关
            String info = "包裹游历📦[" + UserIdMap.getShowName(UserIdMap.getCurrentUid()) + "]一键领取:"
                    + (receive ? "成功" : "未成功")
                    + (actualGain > 0 ? "(+" + actualGain + ")" : "")
                    + (balanceAfter >= 0 ? ";余额:" + balanceAfter + "裹力橙" : "")
                    + ";任务:共" + Log.n(infoScanned) + "个/已完成" + Log.n(infoFinished)
                    + "个/可报名" + Log.n(infoCanAccess) + "个/需报名" + Log.n(infoNeedSignUp)
                    + "个/直塞" + Log.n(infoDirect) + "个/可做" + Log.n(infoAttempted) + "个"
                    + ";攒芝麻粒:成功" + Log.n(infoDone) + "个/预计" + Log.n(infoBeans) + "个裹力橙;";
            RuntimeInfo.getInstance().put(INFO_KEY, info);
            Log.info(info);
        } catch (Throwable t) {
            Log.i(TAG + " 包裹游历执行异常:" + t);
        }
    }

    // ------------------------------------------------------------ 一键领包裹奖励

    /**
     * 任务完成后等待异步落账并一键领取包裹与任务裹力橙；
     * 若首轮领取后 queryTaskRewards 仍有待领余额（偶发异步延迟），最多再补领 2 次。
     */
    private boolean claimAllRewardsAfterTasks(boolean completedTasks) {
        if (completedTasks) {
            TimeUtil.sleep(REWARD_SETTLE_WAIT);
            int pending = queryPendingTaskRewardAmount();
            // 刚做完任务但待领池还没落账时，多等一次再领，避免抢在异步事件前空领
            if (pending == 0 && infoBeans > 0) {
                TimeUtil.sleep(REWARD_SETTLE_WAIT);
                pending = queryPendingTaskRewardAmount();
            }
            if (pending > 0) {
                Log.i("包裹游历📦[待领任务裹力橙]#" + pending + "个，开始一键领取");
            }
        }
        boolean ok = doReceiveAll(1);
        for (int retry = 2; retry <= 3; retry++) {
            if (GATE.isStopped()) {
                break;
            }
            int pendingAfter = queryPendingTaskRewardAmount();
            if (pendingAfter <= 0) {
                break;
            }
            Log.i("包裹游历📦[待领任务裹力橙]仍有" + pendingAfter + "个未领，执行第" + retry + "次补领");
            ok |= doReceiveAll(retry);
        }
        return ok;
    }

    private boolean doReceiveAll(int round) {
        JSONObject response = rpc(RPC_RECEIVE_ALL, JsonUtil.jsonOf());
        if (response == null) {
            return false;
        }
        boolean success = response.optBoolean("success");
        String errorCode = response.optString("errorCode");
        if (success || "S200".equals(errorCode)) {
            Log.other("包裹游历📦[一键领包裹奖励]" + (round > 1 ? "(第" + round + "次补领)" : "") + "#成功");
            return true;
        }
        Log.i("包裹游历📦[一键领包裹奖励]#未成功:" + response.optString("errorCode") + response.optString("msg"));
        return false;
    }

    /** 查询 parcelMap 待领取的任务裹力橙数量，查询失败返回 -1。 */
    private int queryPendingTaskRewardAmount() {
        try {
            JSONObject response = rpc(RPC_QUERY_TASK_REWARDS, JsonUtil.jsonOf());
            if (response == null || (!response.optBoolean("success") && !"S200".equals(response.optString("errorCode")))) {
                return -1;
            }
            JSONObject data = response.optJSONObject("data");
            return data == null ? 0 : data.optInt("rewardAmount", 0);
        } catch (Throwable ignored) {
            return -1;
        }
    }

    /** 查询裹力橙账户当前余额，查询失败返回 -1。 */
    private int queryPointBalance() {
        try {
            JSONObject response = rpc(RPC_QUERY_POINT_ACCOUNT, JsonUtil.jsonOf());
            if (response == null || (!response.optBoolean("success") && !"S200".equals(response.optString("errorCode")))) {
                return -1;
            }
            JSONObject data = response.optJSONObject("data");
            if (data == null) {
                return -1;
            }
            String bal = data.optString("balance", "");
            return bal.isEmpty() ? -1 : Integer.parseInt(bal.trim());
        } catch (Throwable ignored) {
            return -1;
        }
    }

    // ------------------------------------------------------------ 连续向前冲（棋盘格）

    /**
     * 连续向前冲：报名可报的棋盘组 → 反复掷骰子走格直到进度 100% → grant 领主奖励。
     * <p>每轮先 queryLatest 看当前棋盘状态：
     * <ul>
     *   <li>没有棋盘（响应无 data）→ 从 board.list 里挑<b>金额最大的红包</b>报名；</li>
     *   <li>进度已满（progress&gt;=100）→ grant 领奖，领完再挑下一个最大红包；</li>
     *   <li>进度未满 → 掷骰子（一次 rollTimesMax 次），继续下一轮。</li>
     * </ul>
     * 同一时间只能跑一个棋盘（switchAction 控制换组），所以换组必须靠 signup 切换，
     * 不能一次把 board.list 里所有 allowSignUp 的组全报名，否则当前棋盘会乱。
     */
    private boolean doBoardGame() {
        Set<String> grantedOrderIds = new HashSet<>();
        Set<String> handledTaskIds = new HashSet<>();
        int signed = 0;
        int rolls = 0;
        for (int round = 0; round < 20; round++) {
            if (GATE.isStopped()) {
                break;
            }
            JSONObject latest = rpc(RPC_BOARD_QUERY_LATEST, JsonUtil.jsonOf());
            JSONObject data = latest == null ? null : latest.optJSONObject("data");
            if (data == null) {
                // 当前没有棋盘在跑：挑金额最大的红包报名
                if (signupBestRedPacket(handledTaskIds)) {
                    signed++;
                } else {
                    break;
                }
                continue;
            }
            String orderId = data.optString("orderId", "");
            String taskId = data.optString("taskId", "");
            if (orderId.isEmpty()) {
                break;
            }
            handledTaskIds.add(taskId);
            double progress = data.optDouble("progress", 0);
            if (progress >= 100) {
                // 进度达标：领主奖励（同一 orderId 只领一次）
                if (grantedOrderIds.contains(orderId)) {
                    // 这盘已经领过了 → 换下一组（挑金额最大的红包）
                    if (signupBestRedPacket(handledTaskIds)) {
                        signed++;
                    } else {
                        break;
                    }
                    continue;
                }
                if (grantBoardReward(orderId)) {
                    grantedOrderIds.add(orderId);
                }
                continue;
            }
            // 进度未满：掷骰子走格
            JSONObject consumerRule = data.optJSONObject("consumerRule");
            int rollTimes = consumerRule == null ? 10 : consumerRule.optInt("rollTimesMax", 10);
            if (rollTimes <= 0) {
                rollTimes = 1;
            }
            JSONObject rollResp = rpc(RPC_BOARD_ROLL, JsonUtil.jsonOf("orderId", orderId, "rollTimes", rollTimes));
            rolls++;
            if (rollResp == null) {
                break;
            }
        }
        if (signed > 0 || rolls > 0) {
            Log.i("包裹游历📦[连续向前冲]报名" + signed + "组/掷骰" + rolls + "轮");
            return true;
        }
        Log.i("包裹游历📦[连续向前冲]无可掷棋盘");
        return false;
    }

    /**
     * 从 board.list 里挑出<b>金额最大的红包</b>并报名。
     * <p>红包判定用奖励标题含「红包」；金额取 material.rewardsValue（面值），
     * 取不到时从标题「0.78元红包」里解析。
     * <p>handledTaskIds 是已报名/已跑完的棋盘组，全部排除，避免反复选同一组。
     *
     * @return 报名成功返回 true
     */
    private boolean signupBestRedPacket(Set<String> handledTaskIds) {
        if (GATE.isStopped()) {
            return false;
        }
        JSONObject response = rpc(RPC_BOARD_LIST, JsonUtil.jsonOf());
        if (response == null || !response.optBoolean("success")) {
            return false;
        }
        JSONArray groups = response.optJSONArray("data");
        if (groups == null || groups.length() == 0) {
            return false;
        }
        String bestTaskId = "";
        String bestTitle = "";
        double bestValue = -1;
        for (int i = 0; i < groups.length(); i++) {
            JSONObject group = groups.optJSONObject(i);
            if (group == null) {
                continue;
            }
            JSONObject rule = group.optJSONObject("rule");
            if (rule == null || !rule.optBoolean("allowSignUp")) {
                continue;
            }
            String taskId = group.optString("taskId", "");
            if (taskId.isEmpty() || handledTaskIds.contains(taskId)) {
                continue;
            }
            JSONObject reward = group.optJSONObject("reward");
            String itemTitle = reward == null ? "" : reward.optString("itemTitle", "");
            if (!itemTitle.contains("红包")) {
                continue;
            }
            double value = rewardValue(group, reward);
            if (value <= bestValue) {
                continue;
            }
            bestValue = value;
            bestTaskId = taskId;
            bestTitle = itemTitle;
        }
        if (bestTaskId.isEmpty()) {
            return false;
        }
        JSONObject signup = rpc(RPC_BOARD_SIGNUP, JsonUtil.jsonOf("taskId", bestTaskId));
        if (signup == null || !(signup.optBoolean("success") || "S200".equals(signup.optString("errorCode")))) {
            Log.i("包裹游历📦[连续向前冲]报名棋盘组#" + bestTaskId + "未成功");
            return false;
        }
        handledTaskIds.add(bestTaskId);
        Log.i("包裹游历📦[连续向前冲]选定最大红包#" + bestTitle + "(" + bestValue + "元) 报名棋盘组#" + bestTaskId);
        return true;
    }

    /** 奖励面值：优先 material.rewardsValue，其次从「0.78元红包」标题里解析 */
    private static double rewardValue(JSONObject group, JSONObject reward) {
        JSONObject material = group.optJSONObject("material");
        String raw = material == null ? "" : material.optString("rewardsValue", "");
        if (!raw.isEmpty()) {
            try {
                return Double.parseDouble(raw.trim());
            } catch (Throwable ignored) {
            }
        }
        String title = reward == null ? "" : reward.optString("itemTitle", "");
        int idx = title.indexOf('元');
        if (idx > 0) {
            try {
                return Double.parseDouble(title.substring(0, idx).trim());
            } catch (Throwable ignored) {
            }
        }
        return 0;
    }

    /** 进度 100% 后领取棋盘主奖励（如 0.78 元红包），返回是否领成功 */
    private boolean grantBoardReward(String orderId) {
        if (GATE.isStopped()) {
            return false;
        }
        JSONObject response = rpc(RPC_BOARD_GRANT, JsonUtil.jsonOf("orderId", orderId));
        if (response == null) {
            return false;
        }
        boolean ok = response.optBoolean("success") || "S200".equals(response.optString("errorCode"));
        JSONObject data = response.optJSONObject("data");
        String title = "";
        if (data != null) {
            JSONObject instance = data.optJSONObject("rewardInstance");
            if (instance != null) {
                title = instance.optString("itemTitle", "");
            }
        }
        if (ok) {
            Log.other("包裹游历📦[连续向前冲]主奖励领取#" + (title.isEmpty() ? "成功" : title));
            return true;
        }
        Log.i("包裹游历📦[连续向前冲]主奖励领取#未成功:" + response.optString("errorCode") + response.optString("msg"));
        return false;
    }

    // ------------------------------------------------------------ 攒芝麻粒任务

    private boolean doPromoTasks() {
        JSONObject response = rpc(RPC_LIST, JsonUtil.jsonOf("consultAccessFlag", true, "taskCenInfo", TASK_CEN_INFO));
        if (response == null || !response.optBoolean("success")) {
            Log.i("包裹游历📦[攒芝麻粒]任务列表查询失败");
            return false;
        }
        listQueryOk = true;
        JSONArray list = response.optJSONArray("taskDetailList");
        if (list == null || list.length() == 0) {
            Log.i("包裹游历📦[攒芝麻粒]没有任务");
            return false;
        }
        int scanned = 0;
        int attempted = 0;
        int done = 0;
        for (int i = 0; i < list.length(); i++) {
            if (GATE.isStopped()) {
                break;
            }
            JSONObject task = list.optJSONObject(i);
            if (task == null) {
                continue;
            }
            scanned++;
            String appletId = task.optString("taskId");
            if (appletId.isEmpty()) {
                appletId = task.optString("appletId");
            }
            String title = taskTitle(task);
            boolean canAccess = task.optBoolean("canAccess");
            int current = task.optInt("periodCurrentCompleteNum");
            int total = task.optInt("periodTotalCompleteNum");
            if (canAccess) {
                infoCanAccess++;
            }
            if (task.optBoolean("needSignUp")) {
                infoNeedSignUp++;
            }
            if (total > 0 && current >= total) {
                infoFinished++;
                Log.i("包裹游历📦[攒芝麻粒]跳过[" + title + "] 已完成 " + current + "/" + total);
                continue;
            }
            if (appletId.isEmpty()) {
                continue;
            }
            // 只做「直塞」任务：immediateClaim=true 且 sendCampTriggerType=USER_TRIGGER。
            // 其余（EVENT_TRIGGER / immediateClaim=false）要真实浏览或行为，send 会被服务端拒：
            // [10000005]参数错误, promoprod不允许完成事件规则任务
            if (!"USER_TRIGGER".equals(task.optString("sendCampTriggerType")) || !isImmediateClaim(task)) {
                Log.i("包裹游历📦[攒芝麻粒]跳过[" + title + "] 需真实浏览/行为（事件规则任务）");
                continue;
            }
            infoDirect++;
            attempted++;
            if (canAccess) {
                // 已有报名记录时才先尝试补发，未报名则直接走报名，避免无谓的失败请求。
                if (trigger(appletId, "send")) {
                    done++;
                    infoBeans += rewardOf(task);
                    Log.other("包裹游历📦[攒芝麻粒][" + title + "]#成功(补发)");
                    continue;
                }
            }
            if (task.optBoolean("needSignUp") && !canAccess) {
                Log.i("包裹游历📦[攒芝麻粒][" + title + "]今日报名次数已用完#未成功");
                continue;
            }
            if (trigger(appletId, "signup")) {
                if (trigger(appletId, "send")) {
                    done++;
                    infoBeans += rewardOf(task);
                    Log.other("包裹游历📦[攒芝麻粒][" + title + "]#成功");
                    continue;
                }
            }
            Log.i("包裹游历📦[攒芝麻粒][" + title + "]#未成功");
        }
        infoScanned = scanned;
        infoAttempted = attempted;
        infoDone = done;
        Log.i("包裹游历📦[攒芝麻粒]本轮扫描 " + scanned + " 个任务，可做 " + attempted + " 个，成功 " + done + " 个");
        return done > 0;
    }

    private boolean trigger(String appletId, String stageCode) {
        JSONObject payload = JsonUtil.jsonOf("appletId", appletId, "retryFlag", "true", "stageCode", stageCode, "taskCenInfo", TASK_CEN_INFO);
        JSONObject response = rpc(RPC_TRIGGER, payload);
        if (response == null) {
            return false;
        }
        JSONObject campTriggerInfo = response.optJSONObject("campTriggerInfo");
        String status = campTriggerInfo == null ? "" : campTriggerInfo.optString("status");
        if (response.optBoolean("success") && "SUCCESS".equals(status)) {
            return true;
        }
        String subMsg = response.optString("sub_msg");
        if (subMsg.isEmpty()) {
            subMsg = response.optString("msg");
        }
        String raw = response.toString();
        if (raw.length() > 400) {
            raw = raw.substring(0, 400);
        }
        Log.i("包裹游历📦[攒芝麻粒]" + appletId + " " + stageCode + " 失败:" + status + subMsg + " 响应=" + raw);
        return false;
    }

    private boolean isImmediateClaim(JSONObject task) {
        JSONObject ext = task.optJSONObject("taskExtProps");
        if (ext == null) {
            return false;
        }
        String detail = ext.optString("TASK_MORPHO_DETAIL");
        if (detail.isEmpty()) {
            return false;
        }
        try {
            return new JSONObject(detail).optBoolean("immediateClaim");
        } catch (JSONException ignored) {
            return false;
        }
    }

    /** 任务奖励数量（裹力橙），用于 info 日志统计。 */
    private static int rewardOf(JSONObject task) {
        JSONObject material = task.optJSONObject("taskMaterial");
        String rewards = material == null ? "" : material.optString("rewards", "");
        try {
            return rewards.isEmpty() ? 0 : Integer.parseInt(rewards.trim());
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private String taskTitle(JSONObject task) {
        String name = task.optString("taskName");
        if (!name.isEmpty()) {
            return name;
        }
        JSONObject material = task.optJSONObject("taskMaterial");
        if (material != null) {
            String mainTitle = material.optString("taskMainTitle");
            if (!mainTitle.isEmpty()) {
                return mainTitle;
            }
            String subTitle = material.optString("subTitle");
            if (!subTitle.isEmpty()) {
                return subTitle;
            }
        }
        JSONArray prizes = task.optJSONArray("prizeDetailDTOList");
        if (prizes != null && prizes.length() > 0) {
            JSONObject prize = prizes.optJSONObject(0);
            if (prize != null) {
                JSONObject base = prize.optJSONObject("prizeBaseInfoDTO");
                if (base != null) {
                    String prizeName = base.optString("prizeName");
                    if (!prizeName.isEmpty()) {
                        return prizeName;
                    }
                }
            }
        }
        return task.optString("taskId");
    }

    // ------------------------------------------------------------ 工具


    private JSONObject rpc(String method, JSONObject requestData) {
        if (GATE.isStopped() || !GATE.tryRequest(method, maxAttemptsFor(method))
                || !GATE.consumeBudget(categoryOf(method))) {
            return null;
        }
        JSONObject response;
        try {
            response = new JSONObject(ApplicationHook.requestString(method,
                    new JSONArray().put(requestData).toString()));
        } catch (Throwable t) {
            Log.i(TAG + " RPC异常 " + method + ":" + t);
            GATE.record(MemberResultPolicy.Outcome.RETRYABLE);
            GATE.sleep();
            return null;
        }
        GATE.record(response);
        GATE.sleep();
        return response;
    }
}