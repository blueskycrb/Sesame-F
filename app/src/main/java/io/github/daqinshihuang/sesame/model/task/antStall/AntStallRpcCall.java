package io.github.daqinshihuang.sesame.model.task.antStall;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.util.Status;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.util.RandomUtil;

import java.util.UUID;

/**
 * @author Constanline
 * @since 2023/08/22
 */
public class AntStallRpcCall {
//    private static final String VERSION = "0.1.2312271038.27";
    public static final String VERSION = "0.1.2409191354.26";

    /**
     * 统一请求入口：先过新村请求闸门（熔断 / 同 key 尝试上限 / 对应分类每日预算），再发 RPC；
     * 异常与响应都登记结果并按统一节拍等待下一次。闸门拒绝时返回 null（调用方经
     * {@code AntStall.parse(raw)} 得到 null，走失败分支，不抛 NPE）。
     */
    private static String call(String api, String args, String detail) {
        String category = categoryOf(api);
        if (!StallRequestGate.allow(requestKey(api, detail), category)) {
            return null;
        }
        String raw;
        try {
            raw = ApplicationHook.requestString(api, args);
        } catch (Throwable t) {
            StallRequestGate.recordFailure();
            StallRequestGate.sleep();
            return null;
        }
        StallRequestGate.record(raw);
        StallRequestGate.sleep();
        return raw;
    }

    /** RPC 方法对应的每日预算分类（新村分类见 {@link MemberActionBudget#CAT_STALL_HOME} 等）。 */
    static String categoryOf(String api) {
        if (api == null) {
            return MemberActionBudget.CAT_STALL_OTHER;
        }
        if (api.startsWith("com.alipay.antstall.self.")
                || api.equals("com.alipay.antstall.shop.list")
                || api.equals("com.alipay.antstall.rank.invite.open")) {
            return MemberActionBudget.CAT_STALL_HOME;
        }
        if (api.equals("com.alipay.antstall.friend.home")) {
            return MemberActionBudget.CAT_STALL_FRIEND;
        }
        if (api.equals("com.alipay.antstall.task.list")
                || api.equals("com.alipay.antstall.sign.today")
                || api.equals("com.alipay.antstall.task.finish")
                || api.equals("com.alipay.antstall.task.award")
                || api.equals("com.alipay.antstall.task.benefit")
                || api.equals("com.alipay.antiep.finishTask")
                || api.equals("com.alipay.antiep.receiveTaskAward")
                || api.equals("com.alipay.adexchange.ad.facade.xlightPlugin")
                || api.equals("com.alipay.adtask.biz.mobilegw.service.interaction.finish")
                || api.equals("alipay.antmember.callApp.queryCallAppSchema")) {
            return MemberActionBudget.CAT_STALL_TASK;
        }
        if (api.startsWith("com.alipay.antstall.user.shop.")
                || api.startsWith("com.alipay.antstall.friend.shop.sendback")) {
            return MemberActionBudget.CAT_STALL_SHOP;
        }
        if (api.startsWith("com.alipay.antstall.manure.")
                || api.equals("com.alipay.antstall.dynamic.loss")) {
            return MemberActionBudget.CAT_STALL_MANURE;
        }
        if (api.equals("com.alipay.antiep.shareP2P")
                || api.equals("com.alipay.antiep.achieveBeShareP2P")
                || api.equals("com.alipay.antstall.rank.invite.register")
                || api.equals("com.alipay.antstall.friend.invite.register")) {
            return MemberActionBudget.CAT_STALL_HELP;
        }
        if (api.equals("com.alipay.antstall.letter.list")
                || api.startsWith("com.alipay.antstall.project.")) {
            return MemberActionBudget.CAT_STALL_PROJECT;
        }
        if (api.equals("com.alipay.antstall.friend.nextTicketFriend")
                || api.equals("com.alipay.antstall.friend.paste.ticket")) {
            return MemberActionBudget.CAT_STALL_TICKET;
        }
        return MemberActionBudget.CAT_STALL_OTHER;
    }

    /**
     * 单轮尝试上限的 key：方法名 + 关键参数（taskType / friendUserId / shopId / seatId / projectId 等）。
     * 同一轮里不同好友、不同任务、不同摊位的请求互不挤占尝试次数。
     */
    static String requestKey(String api, String detail) {
        String head = api == null ? "" : api;
        String d = detail == null ? "" : detail.trim();
        return d.isEmpty() ? head : head + ":" + d;
    }

    public static String home() {
        return call("com.alipay.antstall.self.home",
                "[{\"arouseAppParams\":{},\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\"" +
                        VERSION + "\"}]", "");
    }

    public static String selfHome(String villageType) {
        if (villageType.isEmpty()) {
            return home();
        }
        String args = "[{\"source\":\"ANTFARM\",\"villageType\":\"" + villageType + "\"}]";
        return call("com.alipay.antstall.self.home", args, villageType);
    }

    public static String settle(String assetId, double settleCoin) {
        return call("com.alipay.antstall.self.settle",
                "[{\"assetId\":\"" + assetId + "\",\"coinType\":\"MASTER\",\"settleCoin\":" + settleCoin +
                        ",\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\""
                        + VERSION + "\"}]", assetId);
    }

    public static String shopList() {
        return call("com.alipay.antstall.shop.list",
                "[{\"freeTop\":false,\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\"" +
                        VERSION + "\"}]", "");
    }

    public static String preOneKeyClose() {
        return call("com.alipay.antstall.user.shop.close.preOneKey",
                "[{\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\""
                        + VERSION + "\"}]", "");
    }

    public static String oneKeyClose() {
        return call("com.alipay.antstall.user.shop.oneKeyClose",
                "[{\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\""
                        + VERSION + "\"}]", "");
    }

    public static String shopClosePre(String shopId, String billNo) {
        return call("com.alipay.antstall.user.shop.close.pre",
                "[{\"billNo\":\"" + billNo + "\",\"shopId\":\"" + shopId +
                        "\",\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\"" + VERSION + "\"}]", shopId);
    }

    public static String shopClose(String shopId) {
        return call("com.alipay.antstall.user.shop.close",
                "[{\"shopId\":\"" + shopId + "\",\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\"" + VERSION + "\"}]", shopId);
    }

    public static String oneKeyOpen() {
        return call("com.alipay.antstall.user.shop.oneKeyOpen",
                "[{\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\""
                        + VERSION + "\"}]", "");
    }

    public static String shopOpen(String friendSeatId, String friendUserId, String shopId) {
        return call("com.alipay.antstall.user.shop.open",
                "[{\"friendSeatId\":\"" + friendSeatId + "\",\"friendUserId\":\"" + friendUserId + "\",\"shopId\":\"" +
                        shopId + "\",\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\"" + VERSION + "\"}]", shopId);
    }

    public static String rankCoinDonate() {
        return call("com.alipay.antstall.rank.coin.donate",
                "[{\"source\":\"ANTFARM\",\"systemType\":\"android\",\"version\":\"" + VERSION + "\"}]", "");
    }

    public static String friendHome(String userId) {
        return call("com.alipay.antstall.friend.home",
                "[{\"arouseAppParams\":{},\"friendUserId\":\"" + userId +
                        "\",\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\"" + VERSION + "\"}]", userId);
    }


    public static String taskList() {
        if (Status.hasFlagToday(StallClock.dayScoped("antstall::blockTask", System.currentTimeMillis()))){return null;}
        return call("com.alipay.antstall.task.list",                "[{\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\"" +
                        VERSION + "\"}]", "");
    }

    public static String signToday() {
        return call("com.alipay.antstall.sign.today",
                "[{\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\"" +
                        VERSION + "\"}]", "");
    }

    public static String finishTask(String taskType) {
        String outBizNo = taskType + "_" + System.currentTimeMillis();
        return call("com.alipay.antiep.finishTask",
                "[{\"outBizNo\":\"" + outBizNo +
                        "\",\"requestType\":\"RPC\",\"sceneCode\":\"ANTSTALL_TASK\",\"source\":\"AST\",\"systemType\":\"android\",\"taskType\":\"" +
                        taskType + "\",\"version\":\"" + VERSION + "\"}]", taskType);
    }

    public static String xlightPlugin() {
        return call("com.alipay.adexchange.ad.facade.xlightPlugin",
                "[{\"positionRequest\":{\"extMap\":{\"xlightPlayInstanceId\":\"300004\"},\"referInfo\":{}," +
                        "\"spaceCode\":\"ANT_FARM_NEW_VILLAGE\"},\"sdkPageInfo\":{\"adComponentType\":\"FEEDS\"," +
                        "\"adComponentVersion\":\"4.11.13\",\"enableFusion\":true,\"networkType\":\"WIFI\"," +
                        "\"pageFrom\":\"ch_url-https://68687809.h5app.alipay.com/www/game.html\",\"pageNo\":1," +
                        "\"pageUrl\":\"https://render.alipay.com/p/yuyan/180020010001256918/multi-stage-task.html?caprMode=sync&spaceCodeFeeds=ANT_FARM_NEW_VILLAGE&usePlayLink=true&xlightPlayInstanceId=300004\"," +
                        "\"session\":\"u_54b721d9fffd6_1904b8eba8f\",\"unionAppId\":\"2060090000304921\"," +
                        "\"usePlayLink\":\"true\",\"xlightSDKType\":\"h5\",\"xlightSDKVersion\":\"4.11.13\"}}]", "");
    }

    public static String finish(String playBizId, JSONObject jsonObject) {
        return call("com.alipay.adtask.biz.mobilegw.service.interaction.finish",
                "[{\"extendInfo\":{\"iepTaskSceneCode\":\"ANTSTALL_TASK\",\"iepTaskType\":" +
                        "\"ANTSTALL_XLIGHT_VARIABLE_AWARD\"},\"playBizId\":\"" + playBizId +
                        "\",\"playEventInfo\":" + jsonObject + ",\"source\":\"adx\" }]", playBizId);
    }

    public static String queryCallAppSchema(String sceneCode) {
        return call("alipay.antmember.callApp.queryCallAppSchema",
                "[{\"sceneCode\":\"" + sceneCode + "\" }]", sceneCode);
    }

    public static String receiveTaskAward(String taskType) {
        return call("com.alipay.antiep.receiveTaskAward",
                "[{\"ignoreLimit\":true,\"requestType\":\"RPC\",\"sceneCode\":\"ANTSTALL_TASK\",\"source\":\"AST\",\"systemType\":\"android\",\"taskType\":\"" +
                        taskType + "\",\"version\":\"" + VERSION + "\"}]", taskType);
    }

    public static String taskFinish(String taskType) {
        return call("com.alipay.antstall.task.finish",
                "[{\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"taskType\":\"" + taskType + "\",\"version\":\"" +
                        VERSION + "\"}]", taskType);
    }

    public static String taskAward(String amount, String prizeId, String taskType) {
        return call("com.alipay.antstall.task.award",
                "[{\"amount\":" + amount + ",\"prizeId\":\"" + prizeId +
                        "\",\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"taskType\":\""
                        + taskType + "\",\"version\":\"" + VERSION + "\"}]", taskType);
    }

    public static String taskBenefit() {
        return call("com.alipay.antstall.task.benefit",
                "[{\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\"" +
                        VERSION + "\"}]", "");
    }

    public static String collectManure() {
        return call("com.alipay.antstall.manure.collectManure",
                "[{\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\"" +
                        VERSION + "\"}]", "");
    }

    public static String queryManureInfo() {
        return call("com.alipay.antstall.manure.queryManureInfo",
                "[{\"queryManureType\":\"ANTSTALL\",\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\"" +
                        VERSION + "\"}]", "");
    }

    public static String letterList() {
        String args = "[{\"source\":\"ANTFARM\"}]";
        // [{"nextStart":"","pageSize":15,"source":"ch_appcollect__chsub_my-recentlyUsed","systemType":"android","version":"0.1.2409191354.26"}]
        return call("com.alipay.antstall.letter.list", args, "");
    }

    public static String projectList() {
        return call("com.alipay.antstall.project.list",
                "[{\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\"" + VERSION + "\"}]", "");
    }

    public static String projectDetail(String projectId) {
        return call("com.alipay.antstall.project.detail",
                "[{\"projectId\":\"" + projectId +
                        "\",\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\"" + VERSION + "\"}]", projectId);
    }

    public static String projectDonate(String projectId) {
        return call("com.alipay.antstall.project.donate",
                "[{\"bizNo\":\"" + UUID.randomUUID().toString() + "\",\"projectId\":\"" + projectId +
                        "\",\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\"" + VERSION + "\"}]", projectId);
    }

    public static String roadmap() {
        String args = "[{\"source\":\"ANTFARM\",\"systemType\":\"android\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antstall.village.roadmap", args, "");
    }

    public static String nextVillage() {
        String args = "[{\"source\":\"ANTFARM\",\"systemType\":\"android\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antstall.user.ast.next.village", args, "");
    }

    public static String rankInviteRegister() {
        return call("com.alipay.antstall.rank.invite.register",
                "[{\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\""
                        + VERSION + "\"}]", "");
    }

    public static String friendInviteRegister(String friendUserId) {
        return call("com.alipay.antstall.friend.invite.register",
                "[{\"friendUserId\":\"" + friendUserId
                        + "\",\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\""
                        + VERSION + "\"}]", friendUserId);
    }

    /* 助力好友 */
    public static String shareP2P() {
        return call("com.alipay.antiep.shareP2P",
                "[{\"requestType\":\"RPC\",\"sceneCode\":\"ANTSTALL_P2P_SHARER\",\"source\":\"ANTSTALL\",\"systemType\":\"android\",\"version\":\""
                        + VERSION + "\"}]", "");
    }

    public static String achieveBeShareP2P(String friendUserId) {
        String shareId = Base64.encodeToString((friendUserId + "-" + RandomUtil.getRandom(5) + "ANUTSALTML_2PA_SHARE").getBytes(), Base64.NO_WRAP);
        String args = "[{\"requestType\":\"RPC\",\"sceneCode\":\"ANTSTALL_P2P_SHARER\",\"shareId\":\"" + shareId + "\",\"source\":\"ANTSTALL\"}]";
        return call("com.alipay.antiep.achieveBeShareP2P", args, friendUserId);
    }

    public static String shopSendBackPre(String billNo, String seatId, String shopId, String shopUserId) {
        return call("com.alipay.antstall.friend.shop.sendback.pre",
                "[{\"billNo\":\"" + billNo + "\",\"seatId\":\"" + seatId + "\",\"shopId\":\"" + shopId
                        + "\",\"shopUserId\":\"" + shopUserId
                        + "\",\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\""
                        + VERSION + "\"}]", shopId);
    }

    public static String shopSendBack(String seatId) {
        return call("com.alipay.antstall.friend.shop.sendback",
                "[{\"seatId\":\"" + seatId
                        + "\",\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\""
                        + VERSION + "\"}]", seatId);
    }

    public static String rankInviteOpen() {
        return call("com.alipay.antstall.rank.invite.open",
                "[{\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\""
                        + VERSION + "\"}]", "");
    }

    public static String oneKeyInviteOpenShop(String friendUserId, String mySeatId) {
        return call("com.alipay.antstall.user.shop.oneKeyInviteOpenShop",
                "[{\"friendUserId\":\"" + friendUserId + "\",\"mySeatId\":\"" + mySeatId
                        + "\",\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\""
                        + VERSION + "\"}]", friendUserId);
    }

    public static String dynamicLoss() {
        return call("com.alipay.antstall.dynamic.loss",
                "[{\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\"" + VERSION + "\"}]", "");
    }

    public static String throwManure(JSONArray dynamicList) {
        String detail = dynamicList != null && dynamicList.length() > 0
                ? String.valueOf(dynamicList.optJSONObject(0) == null ? "" : dynamicList.optJSONObject(0).optString("bizId", ""))
                : "";
        return call("com.alipay.antstall.manure.throwManure",
                "[{\"dynamicList\":" + dynamicList
                        + ",\"sendMsg\":false,\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\""
                        + VERSION + "\"}]", detail);
    }

    public static String settleReceivable() {
        return call("com.alipay.antstall.self.settle.receivable",
                "[{\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\""
                        + VERSION + "\"}]", "");
    }

    /**
     * 查找下一个可以贴罚单的好友
     *
     * @return
     */
    public static String nextTicketFriend() {
        String args = "[{\"source\":\"ANTFARM\"}]";
        return call("com.alipay.antstall.friend.nextTicketFriend", args, "");
    }

    /**
     * 贴罚单
     *
     * @return
     */
    public static String pasteTicket(String billNo, String seatId, String shopId, String shopUserId, String seatUserId) {
        return call("com.alipay.antstall.friend.paste.ticket",
                "[{\"billNo\":\"" + billNo + "\",\"seatId\":\"" + seatId + "\",\"shopId\":\"" + shopId
                        + "\",\"shopUserId\":\"" + shopUserId + "\",\"seatUserId\": \"" + seatUserId + "\","
                        + "\"source\":\"ch_appcenter__chsub_9patch\",\"systemType\":\"android\",\"version\":\""
                        + VERSION + "\"}]", seatId);
    }
}
