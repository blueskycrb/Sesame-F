/*
 * ===== Sesame-F 能力融合 =====
 * 本文件移植自上游：Sesame-GR (Dragon813)
 * 原包名：见对应上游仓库（已隔离）
 * 现包名：io.github.daqinshihuang.sesame
 * 说明：保留上游版权与原有能力，仅统一包名、导入与兼容接口。
 */
package io.github.daqinshihuang.sesame.model.task.antBookRead;

import java.util.Locale;

import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.RandomUtil;

/**
 * @author cwj851
 * @since 2024/01/18
 */
public class AntBookReadRpcCall {
    private static final String VERSION = "1.0.1397";

    /* 读书 */
    public static String queryTaskCenterPage() {
        return call("com.alipay.antbookpromo.taskcenter.queryTaskCenterPage",
                "[{\"bannerId\":\"\",\"chInfo\":\"ch_appcenter__chsub_9patch\",\"hasAddHome\":false,\"miniClientVersion\":\"1.0.0\",\"supportFeatures\":[\"prize_task_20230831\"],\"yuyanVersion\":\""
                        + VERSION + "\"}]");
    }

    public static String queryMiniTaskCenterInfo() {
        return call("com.alipay.antbookpromo.minitaskcenter.queryMiniTaskCenterInfo",
                "[{\"chInfo\":\"ch_appcenter__chsub_9patch\",\"hasAddHome\":false,\"isFromSync\":false,\"miniClientVersion\":\"1.0.0\",\"needInfos\":\"\",\"yuyanVersion\":\""
                        + VERSION + "\"}]");
    }

    public static String syncUserReadInfo(String bookId, String chapterId) {
        int readCount = RandomUtil.nextInt(40, 200);
        int readTime = RandomUtil.nextInt(160, 170) * 10000;
        return call("com.alipay.antbookread.biz.mgw.syncUserReadInfo",
                "[{\"bookId\":\"" + bookId
                        + "\",\"chInfo\":\"ch_appcenter__chsub_9patch\",\"chapterId\":\""
                        + chapterId
                        + "\",\"miniClientVersion\":\"1.0.0\",\"readCount\":" + readCount
                        + ",\"readTime\":" + readTime
                        + ",\"timeStamp\":" + System.currentTimeMillis()
                        + ",\"volumeId\":\"\",\"yuyanVersion\":\""
                        + VERSION + "\"}]");
    }

    public static String queryReaderForestEnergyInfo(String bookId) {
        return call("com.alipay.antbookread.biz.mgw.queryReaderForestEnergyInfo",
                "[{\"bookId\":\"" + bookId
                        + "\",\"chInfo\":\"ch_appcenter__chsub_9patch\",\"miniClientVersion\":\"1.0.0\",\"yuyanVersion\":\""
                        + VERSION + "\"}]");
    }

    public static String queryHomePage() {
        return call("com.alipay.antbookread.biz.mgw.queryHomePage",
                "[{\"chInfo\":\"ch_appcenter__chsub_9patch\",\"miniClientVersion\":\"1.0.0\",\"yuyanVersion\":\""
                        + VERSION + "\"}]");
    }

    public static String queryBookCatalogueInfo(String bookId) {
        return call("com.alipay.antbookread.biz.mgw.queryBookCatalogueInfo",
                "[{\"bookId\":\"" + bookId
                        + "\",\"chInfo\":\"ch_appcenter__chsub_9patch\",\"isInit\":true,\"miniClientVersion\":\"1.0.0\",\"order\":1,\"yuyanVersion\":\""
                        + VERSION + "\"}]");
    }

    public static String queryReaderContent(String bookId) {
        return call("com.alipay.antbookread.biz.mgw.queryReaderContent",
                "[{\"bookId\":\"" + bookId
                        + "\",\"chInfo\":\"ch_appcenter__chsub_9patch\",\"isInit\":true,\"miniClientVersion\":\"1.0.0\",\"queryRecommend\":false,\"yuyanVersion\":\""
                        + VERSION + "\"}]");
    }

    /* 任务 */
    public static String queryTreasureBox() {
        return call("com.alipay.antbookpromo.taskcenter.queryTreasureBox",
                "[{\"chInfo\":\"ch_appcenter__chsub_9patch\",\"miniClientVersion\":\"1.0.0\",\"yuyanVersion\":\"1.0.1397\"}]");
    }

    public static String taskFinish(String taskId, String taskType) {
        return call("com.alipay.antbookpromo.taskcenter.taskFinish",
                "[{\"chInfo\":\"ch_appcenter__chsub_9patch\",\"miniClientVersion\":\"1.0.0\",\"taskId\":\""
                        + taskId
                        + "\",\"taskType\":\"" + taskType
                        + "\",\"yuyanVersion\":\"1.0.1397\"}]");
    }

    public static String collectTaskPrize(String taskId, String taskType) {
        return call("com.alipay.antbookpromo.taskcenter.collectTaskPrize",
                "[{\"chInfo\":\"ch_appcenter__chsub_9patch\",\"miniClientVersion\":\"1.0.0\",\"taskId\":\""
                        + taskId
                        + "\",\"taskType\":\"" + taskType
                        + "\",\"yuyanVersion\":\"1.0.1397\"}]");
    }

    public static String queryApplayer() {
        return call("com.alipay.adtask.biz.mobilegw.service.applayer.query",
                "[{\"spaceCode\":\"adPosId#2023112024200071171##sceneCode#null##mediaScene#42##rewardNum#1##spaceCode#READ_LISTEN_BOOK_TREASURE_FEEDS_FUSION##expCode#\"}]");
    }

    public static String serviceTaskFinish(String bizId) {
        return call("com.alipay.adtask.biz.mobilegw.service.task.finish",
                "[{\"bizId\":\"" + bizId + "\"}]");
    }

    public static String serviceTaskQuery(String bizId) {
        return call("com.alipay.adtask.biz.mobilegw.service.task.query",
                "[{\"bizId\":\"" + bizId + "\"}]");
    }

    public static String openTreasureBox() {
        return call("com.alipay.antbookpromo.taskcenter.openTreasureBox",
                "[{\"chInfo\":\"ch_appcenter__chsub_9patch\",\"miniClientVersion\":\"1.0.0\",\"yuyanVersion\":\"1.0.1397\"}]");
    }

    /* 听书 */

    public static String queryEveningForestMainPage() {
        return call("com.alipay.antbooks.biz.mgw.queryEveningForestMainPage",
                "[{\"chInfo\":\"sy_wanansenlin_shouye\",\"miniClientVersion\":\"1.0.0\",\"yuyanVersion\":\"1.0.1397\"}]");
    }

    public static String queryAlbumDetailPage(String albumId) {
        return call("com.alipay.antbooks.biz.mgw.queryAlbumDetailPage",
                "[{\"albumId\":" + albumId
                        + ",\"chInfo\":\"sy_wanansenlin_shouye\",\"miniClientVersion\":\"1.0.0\",\"yuyanVersion\":\"1.0.1397\"}]");
    }

    public static String querySoundUrl(String albumId, String soundId) {
        return call("com.alipay.antbooks.biz.mgw.querySoundUrl",
                "[{\"albumId\":" + albumId
                        + ",\"chInfo\":\"sy_wanansenlin_shouye\",\"miniClientVersion\":\"1.0.0\",\"sceneId\":\"EVENING_FOREST\",\"soundId\":"
                        + soundId + ",\"yuyanVersion\":\"1.0.1397\"}]");
    }

    public static String syncUserPlayData(String albumId, String soundId) {
        return call("com.alipay.antbooks.biz.mgw.syncUserPlayData",
                "[{\"chInfo\":\"sy_wanansenlin_shouye\",\"miniClientVersion\":\"1.0.0\",\"syncingPlayRecordRequestList\":[{\"albumId\":"
                        + albumId + ",\"position\":720,\"soundId\":" + soundId
                        + ",\"timestamp\":"
                        + System.currentTimeMillis() + "}],\"yuyanVersion\":\"1.0.1397\"}]");
    }

    public static String queryPlayPage(String albumId, String soundId) {
        return call("com.alipay.antbooks.biz.mgw.queryPlayPage",
                "[{\"albumId\":" + albumId
                        + ",\"chInfo\":\"sy_wanansenlin_shouye\",\"miniClientVersion\":\"1.0.0\",\"sceneId\":\"EVENING_FOREST\",\"soundId\":"
                        + soundId + ",\"yuyanVersion\":\"1.0.1397\"}]");
    }

    /**
     * 统一请求入口：读书听书的全部 RPC（任务中心/首页/阅读同步/能量回读/任务申报与领奖/宝箱/
     * 听书播放/专辑音源/广告任务）都经此门控。
     * 固定顺序：门控(allow) → 发请求 → 登记结果(record) → 统一节拍(sleep)；异常同样登记失败并节拍。
     * 闸门拒绝返回 "{}"，调用方按 {@code success=false} 空安全跳过。
     */
    public static String call(String api, String data) {
        String category = categoryOf(api, data);
        if (!BookReadRequestGate.allow(requestKey(api, data), category)) {
            return "{}";
        }
        String resp;
        try {
            resp = ApplicationHook.requestString(api, data);
        } catch (Throwable t) {
            BookReadRequestGate.recordFailure();
            Log.record("读书听书 RPC异常：" + api + "[" + t.getClass().getSimpleName() + "]");
            BookReadRequestGate.sleep();
            return "{}";
        }
        BookReadRequestGate.record(resp);
        BookReadRequestGate.sleep();
        return resp;
    }

    /** 同 key 口径：接口路径 + 关键参数（从请求体提取 bookId / chapterId / taskId / albumId / soundId 等）。 */
    static String requestKey(String api, String data) {
        String name = api == null ? "" : api.trim();
        String detail = detailOf(data);
        return detail.isEmpty() ? name : name + "|" + detail;
    }

    /** 从请求体提取稳定标识，用于同一轮内区分不同书籍/章节/任务/专辑，避免互相挤占同 key 上限。 */
    private static String detailOf(String data) {
        if (data == null || data.isEmpty()) {
            return "";
        }
        String[] keys = {"bookId", "chapterId", "taskId", "taskType", "albumId", "soundId", "bizId"};
        for (String k : keys) {
            String v = extractValue(data, k);
            if (!v.isEmpty()) {
                return k + "=" + v;
            }
        }
        return "";
    }

    private static String extractValue(String data, String key) {
        String pat = "\"" + key + "\"";
        int i = data.indexOf(pat);
        if (i < 0) {
            return "";
        }
        i += pat.length();
        while (i < data.length() && Character.isWhitespace(data.charAt(i))) {
            i++;
        }
        if (i >= data.length() || data.charAt(i) != ':') {
            return "";
        }
        i++;
        while (i < data.length() && Character.isWhitespace(data.charAt(i))) {
            i++;
        }
        if (i >= data.length()) {
            return "";
        }
        char c = data.charAt(i);
        if (c == '"') {
            int end = data.indexOf('"', i + 1);
            return end > i + 1 ? data.substring(i + 1, end) : "";
        }
        int j = i;
        while (j < data.length() && (Character.isDigit(data.charAt(j)) || data.charAt(j) == '-' || data.charAt(j) == '.')) {
            j++;
        }
        return j > i ? data.substring(i, j) : "";
    }

    /** 接口路径 → 读书听书分类（book.*），按接口族归到 10 类预算。 */
    static String categoryOf(String api, String data) {
        String lower = api == null ? "" : api.trim().toLowerCase(Locale.ROOT);
        // 阅读能量回读：单一接口，独立上限
        if (lower.contains("antbookread.biz.mgw.queryreaderforestenergyinfo")) {
            return MemberActionBudget.CAT_BOOK_ENERGY;
        }
        // 阅读内容与阅读同步：17 轮阅读循环的主力接口
        if (lower.contains("antbookread.biz.mgw.queryreadercontent")
                || lower.contains("antbookread.biz.mgw.syncuserreadinfo")) {
            return MemberActionBudget.CAT_BOOK_READ;
        }
        // 书籍目录
        if (lower.contains("antbookread.biz.mgw.querybookcatalogueinfo")) {
            return MemberActionBudget.CAT_BOOK_CATALOG;
        }
        // 主页与任务中心（含小程序任务中心入口）
        if (lower.contains("antbookread.biz.mgw.queryhomepage")
                || lower.contains("antbookpromo.taskcenter.querytaskcenterpage")
                || lower.contains("antbookpromo.minitaskcenter.")) {
            return MemberActionBudget.CAT_BOOK_HOME;
        }
        // 任务申报与领奖
        if (lower.contains("antbookpromo.taskcenter.taskfinish")
                || lower.contains("antbookpromo.taskcenter.collecttaskprize")) {
            return MemberActionBudget.CAT_BOOK_TASK;
        }
        // 宝箱查询与开启
        if (lower.contains("antbookpromo.taskcenter.querytreasurebox")
                || lower.contains("antbookpromo.taskcenter.opentreasurebox")) {
            return MemberActionBudget.CAT_BOOK_BOX;
        }
        // 专辑详情与音源
        if (lower.contains("antbooks.biz.mgw.queryalbumdetailpage")
                || lower.contains("antbooks.biz.mgw.querysoundurl")) {
            return MemberActionBudget.CAT_BOOK_ALBUM;
        }
        // 听书播放页与播放进度同步
        if (lower.contains("antbooks.biz.mgw.queryeveningforestmainpage")
                || lower.contains("antbooks.biz.mgw.queryplaypage")
                || lower.contains("antbooks.biz.mgw.syncuserplaydata")) {
            return MemberActionBudget.CAT_BOOK_LISTEN;
        }
        // 广告任务（广告位层 + 任务查询/完成）
        if (lower.contains("adtask.biz.mobilegw.service.")) {
            return MemberActionBudget.CAT_BOOK_ADS;
        }
        return MemberActionBudget.CAT_BOOK_OTHER;
    }
}
