package io.github.daqinshihuang.sesame.model.task.antBookRead;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;

public class BookReadGateTest {

    @Test
    public void resultClassificationKeepsBookReadSemantics() {
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                BookReadRequestGate.classify("{\"success\":true}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                BookReadRequestGate.classify("{\"isSuccess\":true}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                BookReadRequestGate.classify("{\"resultCode\":\"100\"}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                BookReadRequestGate.classify("{\"resultCode\":\"SUCCESS\"}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                BookReadRequestGate.classify("{\"code\":\"100000000\"}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                BookReadRequestGate.classify("{\"errCode\":\"0\"}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                BookReadRequestGate.classify("{\"memo\":\"SUCCESS\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                BookReadRequestGate.classify("{\"resultCode\":\"1009\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                BookReadRequestGate.classify("{\"memo\":\"验证后继续\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                BookReadRequestGate.classify("{\"resultDesc\":\"操作频繁\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNSUPPORTED,
                BookReadRequestGate.classify("{\"resultCode\":\"400000040\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNSUPPORTED,
                BookReadRequestGate.classify("{\"memo\":\"不支持rpc\"}"));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                BookReadRequestGate.classify("{\"resultCode\":\"1004\"}"));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                BookReadRequestGate.classify("{\"memo\":\"参数非法\"}"));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                BookReadRequestGate.classify("{\"memo\":\"活动已结束\"}"));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                BookReadRequestGate.classify("{\"code\":\"102\"}"));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                BookReadRequestGate.classify("{\"memo\":\"服务器正在开小差\"}"));
        // 上限与幂等类按收尾处理，不熔断整轮（同一轮还要继续查任务列表、开宝箱）
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                BookReadRequestGate.classify("{\"success\":false,\"resultDesc\":\"今日听读时长已达上限\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                BookReadRequestGate.classify("{\"success\":false,\"memo\":\"今日上限\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                BookReadRequestGate.classify("{\"success\":false,\"resultDesc\":\"已领取\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                BookReadRequestGate.classify("{\"success\":false,\"resultDesc\":\"今日已完成\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                BookReadRequestGate.classify("{\"resultCode\":\"ALREADY_DONE\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                BookReadRequestGate.classify("{\"resultCode\":\"HAS_RECEIVED\"}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                BookReadRequestGate.classify("{\"resultCode\":\"3000\"}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                BookReadRequestGate.classify("{\"memo\":\"网络超时\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                BookReadRequestGate.classify("{}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                BookReadRequestGate.classify((String) null));
        // ServerGuard 本地冷却回放不是新的服务端失败：不累计熔断
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                BookReadRequestGate.classify("{\"serverGuardReplay\":true,\"error\":1009,\"errorMessage\":\"人气太旺啦\"}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                BookReadRequestGate.classify("  "));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                BookReadRequestGate.classify("not-json"));
    }

    @Test
    public void sameKeyAttemptsFollowCategory() {
        assertEquals(120, BookReadRequestGate.maxAttemptsFor(MemberActionBudget.CAT_BOOK_READ));
        assertEquals(80, BookReadRequestGate.maxAttemptsFor(MemberActionBudget.CAT_BOOK_LISTEN));
        assertEquals(80, BookReadRequestGate.maxAttemptsFor(MemberActionBudget.CAT_BOOK_TASK));
        assertEquals(60, BookReadRequestGate.maxAttemptsFor(MemberActionBudget.CAT_BOOK_ENERGY));
        assertEquals(40, BookReadRequestGate.maxAttemptsFor(MemberActionBudget.CAT_BOOK_HOME));
        assertEquals(40, BookReadRequestGate.maxAttemptsFor(MemberActionBudget.CAT_BOOK_ALBUM));
        assertEquals(40, BookReadRequestGate.maxAttemptsFor(MemberActionBudget.CAT_BOOK_CATALOG));
        assertEquals(40, BookReadRequestGate.maxAttemptsFor(MemberActionBudget.CAT_BOOK_ADS));
        assertEquals(20, BookReadRequestGate.maxAttemptsFor(MemberActionBudget.CAT_BOOK_BOX));
        assertEquals(6, BookReadRequestGate.maxAttemptsFor(MemberActionBudget.CAT_BOOK_OTHER));
    }

    @Test
    public void categoryMappingCoversAllBookFamilies() {
        assertEquals(MemberActionBudget.CAT_BOOK_HOME,
                AntBookReadRpcCall.categoryOf("com.alipay.antbookpromo.taskcenter.queryTaskCenterPage", ""));
        assertEquals(MemberActionBudget.CAT_BOOK_HOME,
                AntBookReadRpcCall.categoryOf("com.alipay.antbookpromo.minitaskcenter.queryMiniTaskCenterInfo", ""));
        assertEquals(MemberActionBudget.CAT_BOOK_HOME,
                AntBookReadRpcCall.categoryOf("com.alipay.antbookread.biz.mgw.queryHomePage", ""));
        assertEquals(MemberActionBudget.CAT_BOOK_READ,
                AntBookReadRpcCall.categoryOf("com.alipay.antbookread.biz.mgw.queryReaderContent", ""));
        assertEquals(MemberActionBudget.CAT_BOOK_READ,
                AntBookReadRpcCall.categoryOf("com.alipay.antbookread.biz.mgw.syncUserReadInfo", ""));
        assertEquals(MemberActionBudget.CAT_BOOK_ENERGY,
                AntBookReadRpcCall.categoryOf("com.alipay.antbookread.biz.mgw.queryReaderForestEnergyInfo", ""));
        assertEquals(MemberActionBudget.CAT_BOOK_CATALOG,
                AntBookReadRpcCall.categoryOf("com.alipay.antbookread.biz.mgw.queryBookCatalogueInfo", ""));
        assertEquals(MemberActionBudget.CAT_BOOK_TASK,
                AntBookReadRpcCall.categoryOf("com.alipay.antbookpromo.taskcenter.taskFinish", ""));
        assertEquals(MemberActionBudget.CAT_BOOK_TASK,
                AntBookReadRpcCall.categoryOf("com.alipay.antbookpromo.taskcenter.collectTaskPrize", ""));
        assertEquals(MemberActionBudget.CAT_BOOK_BOX,
                AntBookReadRpcCall.categoryOf("com.alipay.antbookpromo.taskcenter.queryTreasureBox", ""));
        assertEquals(MemberActionBudget.CAT_BOOK_BOX,
                AntBookReadRpcCall.categoryOf("com.alipay.antbookpromo.taskcenter.openTreasureBox", ""));
        assertEquals(MemberActionBudget.CAT_BOOK_LISTEN,
                AntBookReadRpcCall.categoryOf("com.alipay.antbooks.biz.mgw.queryEveningForestMainPage", ""));
        assertEquals(MemberActionBudget.CAT_BOOK_LISTEN,
                AntBookReadRpcCall.categoryOf("com.alipay.antbooks.biz.mgw.queryPlayPage", ""));
        assertEquals(MemberActionBudget.CAT_BOOK_LISTEN,
                AntBookReadRpcCall.categoryOf("com.alipay.antbooks.biz.mgw.syncUserPlayData", ""));
        assertEquals(MemberActionBudget.CAT_BOOK_ALBUM,
                AntBookReadRpcCall.categoryOf("com.alipay.antbooks.biz.mgw.queryAlbumDetailPage", ""));
        assertEquals(MemberActionBudget.CAT_BOOK_ALBUM,
                AntBookReadRpcCall.categoryOf("com.alipay.antbooks.biz.mgw.querySoundUrl", ""));
        assertEquals(MemberActionBudget.CAT_BOOK_ADS,
                AntBookReadRpcCall.categoryOf("com.alipay.adtask.biz.mobilegw.service.applayer.query", ""));
        assertEquals(MemberActionBudget.CAT_BOOK_ADS,
                AntBookReadRpcCall.categoryOf("com.alipay.adtask.biz.mobilegw.service.task.finish", ""));
        assertEquals(MemberActionBudget.CAT_BOOK_ADS,
                AntBookReadRpcCall.categoryOf("com.alipay.adtask.biz.mobilegw.service.task.query", ""));
        assertEquals(MemberActionBudget.CAT_BOOK_OTHER,
                AntBookReadRpcCall.categoryOf("alipay.unknown.rpc", ""));
    }

    @Test
    public void requestKeyCombinesApiAndStableParams() {
        assertEquals("api|bookId=B1",
                AntBookReadRpcCall.requestKey("api", "[{\"bookId\":\"B1\",\"chapterId\":\"C2\"}]"));
        assertEquals("api|taskId=T9",
                AntBookReadRpcCall.requestKey("api", "[{\"taskId\":\"T9\",\"taskType\":\"READ\"}]"));
        assertEquals("api|albumId=12",
                AntBookReadRpcCall.requestKey("api", "[{\"albumId\":12,\"soundId\":34}]"));
        assertEquals("api|bizId=zz",
                AntBookReadRpcCall.requestKey("api", "[{\"bizId\":\"zz\"}]"));
        assertEquals("api",
                AntBookReadRpcCall.requestKey("api", "[{}]"));
        assertEquals("api",
                AntBookReadRpcCall.requestKey("api", null));
    }
}
