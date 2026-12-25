package io.github.daqinshihuang.sesame.model.normal.answerAI;

import org.junit.Test;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.SocketTimeoutException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class AnswerAIResultPolicyTest {

    private static final List<String> AB = Arrays.asList("北京", "上海");

    @Test
    public void classifyHttpSuccessAndFailures() throws Exception {
        assertEquals(AnswerAIResultPolicy.Outcome.SUCCESS, AnswerAIResultPolicy.classifyHttp(200));
        assertEquals(AnswerAIResultPolicy.Outcome.TIMEOUT, AnswerAIResultPolicy.classifyHttp(408));
        assertEquals(AnswerAIResultPolicy.Outcome.RATE_LIMITED, AnswerAIResultPolicy.classifyHttp(429));
        assertEquals(AnswerAIResultPolicy.Outcome.UNAUTHORIZED, AnswerAIResultPolicy.classifyHttp(401));
        assertEquals(AnswerAIResultPolicy.Outcome.UNAUTHORIZED, AnswerAIResultPolicy.classifyHttp(403));
        assertEquals(AnswerAIResultPolicy.Outcome.BAD_REQUEST, AnswerAIResultPolicy.classifyHttp(400));
        assertEquals(AnswerAIResultPolicy.Outcome.BAD_REQUEST, AnswerAIResultPolicy.classifyHttp(404));
        assertEquals(AnswerAIResultPolicy.Outcome.SERVER_BUSY, AnswerAIResultPolicy.classifyHttp(500));
        assertEquals(AnswerAIResultPolicy.Outcome.SERVER_BUSY, AnswerAIResultPolicy.classifyHttp(503));
        assertEquals(AnswerAIResultPolicy.Outcome.UNKNOWN, AnswerAIResultPolicy.classifyHttp(302));
    }

    @Test
    public void classifyErrorKinds() throws Exception {
        assertEquals(AnswerAIResultPolicy.Outcome.TIMEOUT,
                AnswerAIResultPolicy.classifyError(new SocketTimeoutException("read timed out")));
        assertEquals(AnswerAIResultPolicy.Outcome.TIMEOUT,
                AnswerAIResultPolicy.classifyError(new InterruptedIOException("timeout")));
        assertEquals(AnswerAIResultPolicy.Outcome.NETWORK,
                AnswerAIResultPolicy.classifyError(new IOException("connection reset")));
        assertEquals(AnswerAIResultPolicy.Outcome.TIMEOUT,
                AnswerAIResultPolicy.classifyError(new RuntimeException("request timeout")));
        assertEquals(AnswerAIResultPolicy.Outcome.UNKNOWN,
                AnswerAIResultPolicy.classifyError(new IllegalStateException("boom")));
        assertEquals(AnswerAIResultPolicy.Outcome.UNKNOWN,
                AnswerAIResultPolicy.classifyError(null));
    }

    @Test
    public void retryableAndDisableRules() throws Exception {
        assertTrue(AnswerAIResultPolicy.isRetryable(AnswerAIResultPolicy.Outcome.RATE_LIMITED));
        assertTrue(AnswerAIResultPolicy.isRetryable(AnswerAIResultPolicy.Outcome.SERVER_BUSY));
        assertTrue(AnswerAIResultPolicy.isRetryable(AnswerAIResultPolicy.Outcome.TIMEOUT));
        assertTrue(AnswerAIResultPolicy.isRetryable(AnswerAIResultPolicy.Outcome.NETWORK));
        assertFalse(AnswerAIResultPolicy.isRetryable(AnswerAIResultPolicy.Outcome.UNAUTHORIZED));
        assertFalse(AnswerAIResultPolicy.isRetryable(AnswerAIResultPolicy.Outcome.BAD_REQUEST));
        assertFalse(AnswerAIResultPolicy.isRetryable(AnswerAIResultPolicy.Outcome.EMPTY));
        assertTrue(AnswerAIResultPolicy.shouldDisableProvider(AnswerAIResultPolicy.Outcome.UNAUTHORIZED));
        assertTrue(AnswerAIResultPolicy.shouldDisableProvider(AnswerAIResultPolicy.Outcome.BAD_REQUEST));
        assertFalse(AnswerAIResultPolicy.shouldDisableProvider(AnswerAIResultPolicy.Outcome.RATE_LIMITED));
        assertFalse(AnswerAIResultPolicy.isFailure(AnswerAIResultPolicy.Outcome.SUCCESS));
        assertTrue(AnswerAIResultPolicy.isFailure(AnswerAIResultPolicy.Outcome.EMPTY));
        assertTrue(AnswerAIResultPolicy.isFailure(null));
    }

    @Test
    public void retryDelayExponentialAndCapped() throws Exception {
        assertEquals(800L, AnswerAIResultPolicy.retryDelayMs(1, AnswerAIResultPolicy.Outcome.SERVER_BUSY));
        assertEquals(1_600L, AnswerAIResultPolicy.retryDelayMs(2, AnswerAIResultPolicy.Outcome.TIMEOUT));
        assertEquals(3_200L, AnswerAIResultPolicy.retryDelayMs(3, AnswerAIResultPolicy.Outcome.NETWORK));
        assertEquals(8_000L, AnswerAIResultPolicy.retryDelayMs(60, AnswerAIResultPolicy.Outcome.NETWORK));
    }

    @Test
    public void rateLimitDelayIsLongerAndCapped() throws Exception {
        assertEquals(2_000L, AnswerAIResultPolicy.retryDelayMs(1, AnswerAIResultPolicy.Outcome.RATE_LIMITED));
        assertEquals(4_000L, AnswerAIResultPolicy.retryDelayMs(2, AnswerAIResultPolicy.Outcome.RATE_LIMITED));
        assertEquals(30_000L, AnswerAIResultPolicy.retryDelayMs(60, AnswerAIResultPolicy.Outcome.RATE_LIMITED));
        assertEquals(800L, AnswerAIResultPolicy.retryDelayMs(0, AnswerAIResultPolicy.Outcome.SERVER_BUSY));
    }

    @Test
    public void parseJsonNumberChoice() throws Exception {
        assertEquals(Integer.valueOf(0), AnswerAIResultPolicy.parseChoiceIndex("{\"choice\":1}", AB));
        assertEquals(Integer.valueOf(1), AnswerAIResultPolicy.parseChoiceIndex("{\"choice\":2}", AB));
        assertEquals(Integer.valueOf(1), AnswerAIResultPolicy.parseChoiceIndex("{\"index\":\"2\"}", AB));
    }

    @Test
    public void parseJsonLetterAndTextChoice() throws Exception {
        assertEquals(Integer.valueOf(1), AnswerAIResultPolicy.parseChoiceIndex("{\"answer\":\"B\"}", AB));
        assertEquals(Integer.valueOf(1), AnswerAIResultPolicy.parseChoiceIndex("{\"answer\":\"上海\"}", AB));
        assertEquals(Integer.valueOf(0), AnswerAIResultPolicy.parseChoiceIndex("{\"answer\":\"答案是A\"}", AB));
    }

    @Test
    public void parseFencedAndMultiJsonTakesLast() throws Exception {
        assertEquals(Integer.valueOf(2),
                AnswerAIResultPolicy.parseChoiceIndex("```json\n{\"choice\":3}\n```", Arrays.asList("甲", "乙", "丙")));
        assertEquals(Integer.valueOf(1),
                AnswerAIResultPolicy.parseChoiceIndex("示例 {\"choice\":1} 答案 {\"choice\":2}", AB));
    }

    @Test
    public void parseJsonOutOfRangeFallsBack() throws Exception {
        assertNull(AnswerAIResultPolicy.parseChoiceIndex("{\"choice\":9}", AB));
        assertEquals(Integer.valueOf(0), AnswerAIResultPolicy.parseChoiceIndex("{\"choice\":9,\"answer\":\"A\"}", AB));
    }

    @Test
    public void parsePlainNumberAndLastNumber() throws Exception {
        assertEquals(Integer.valueOf(1), AnswerAIResultPolicy.parseChoiceIndex("2", AB));
        assertEquals(Integer.valueOf(1), AnswerAIResultPolicy.parseChoiceIndex("答案是2", AB));
        assertEquals(Integer.valueOf(2), AnswerAIResultPolicy.parseChoiceIndex("选项 3", Arrays.asList("甲", "乙", "丙")));
        assertEquals(Integer.valueOf(0),
                AnswerAIResultPolicy.parseChoiceIndex("第2题答案是第1项", Arrays.asList("甲", "乙")));
    }

    @Test
    public void parseChoiceLetterVariants() throws Exception {
        assertEquals(Integer.valueOf(1), AnswerAIResultPolicy.parseChoiceIndex("答案：B。", AB));
        assertEquals(Integer.valueOf(1), AnswerAIResultPolicy.parseChoiceIndex("选B", AB));
        assertEquals(Integer.valueOf(2), AnswerAIResultPolicy.parseChoiceIndex("应该选 C", Arrays.asList("甲", "乙", "丙")));
        assertNull(AnswerAIResultPolicy.parseChoiceIndex("选Z", AB));
        assertNull(AnswerAIResultPolicy.parseChoiceIndex("选C", AB));
    }

    @Test
    public void parseExactOptionBeatsLetterMapping() throws Exception {
        // 选项文本本身是「B超」，不应被当成字母 B（第二项）
        assertEquals(Integer.valueOf(0),
                AnswerAIResultPolicy.parseChoiceIndex("B超", Arrays.asList("B超", "CT", "核磁")));
        assertEquals(Integer.valueOf(1),
                AnswerAIResultPolicy.parseChoiceIndex("北京市", Arrays.asList("北京", "北京市", "上海")));
    }

    @Test
    public void parseContainsMatching() throws Exception {
        assertEquals(Integer.valueOf(1),
                AnswerAIResultPolicy.parseChoiceIndex("我认为是「上海」。", AB));
        assertEquals(Integer.valueOf(0),
                AnswerAIResultPolicy.parseChoiceIndex("答案是 上海", Arrays.asList("上海", "北京")));
        assertNull(AnswerAIResultPolicy.parseChoiceIndex("北京或上海都可以", AB));
        assertEquals(Integer.valueOf(0),
                AnswerAIResultPolicy.parseChoiceIndex("可能是北京吧", Arrays.asList("北京", "北京市")));
    }

    @Test
    public void parseNullAndEmptyInputs() throws Exception {
        assertNull(AnswerAIResultPolicy.parseChoiceIndex(null, AB));
        assertNull(AnswerAIResultPolicy.parseChoiceIndex("", AB));
        assertNull(AnswerAIResultPolicy.parseChoiceIndex("1", null));
        assertNull(AnswerAIResultPolicy.parseChoiceIndex("1", Collections.<String>emptyList()));
    }

    @Test
    public void parseOptionsWithNullsDoNotCrash() throws Exception {
        assertEquals(Integer.valueOf(1),
                AnswerAIResultPolicy.parseChoiceIndex("上海", Arrays.asList(null, "上海", "")));
    }

    @Test
    public void pickSearchAnswerMostFrequent() throws Exception {
        String page = "北京是中国的首都，上海是经济中心，北京欢迎你";
        assertEquals("北京", AnswerAIResultPolicy.pickSearchAnswer(page, "首都在哪里", AB));
    }

    @Test
    public void pickSearchAnswerRemovesQuestionText() throws Exception {
        String page = "上海是哪个国家的城市 上海 上海";
        assertEquals("上海", AnswerAIResultPolicy.pickSearchAnswer(page, "上海是哪个国家的城市", AB));
    }

    @Test
    public void pickSearchAnswerDeductsSubstringOption() throws Exception {
        String page = "北京市 北京市";
        assertEquals("北京市", AnswerAIResultPolicy.pickSearchAnswer(
                page, "这是哪里", Arrays.asList("北京", "北京市")));
    }

    @Test
    public void pickSearchAnswerTieTakesEarlierPosition() throws Exception {
        assertEquals("上海", AnswerAIResultPolicy.pickSearchAnswer("先上海后北京", "问题", AB));
        assertEquals("北京", AnswerAIResultPolicy.pickSearchAnswer("先北京后上海", "问题", AB));
    }

    @Test
    public void pickSearchAnswerNormalizesPageAndOptions() throws Exception {
        assertEquals("北 京", AnswerAIResultPolicy.pickSearchAnswer(
                "北　京！北京", "首都在哪里", Arrays.asList("北 京", "上海")));
    }

    @Test
    public void pickSearchAnswerEmptyInputs() throws Exception {
        assertEquals("", AnswerAIResultPolicy.pickSearchAnswer(null, "q", AB));
        assertEquals("", AnswerAIResultPolicy.pickSearchAnswer("", "q", AB));
        assertEquals("", AnswerAIResultPolicy.pickSearchAnswer("北京", "q", null));
        assertEquals("", AnswerAIResultPolicy.pickSearchAnswer("北京", "q", Collections.<String>emptyList()));
        assertEquals("", AnswerAIResultPolicy.pickSearchAnswer("完全无关", "q", AB));
    }

    @Test
    public void blockedPageDetection() throws Exception {
        assertTrue(AnswerAIResultPolicy.isBlockedPage("<html>百度安全验证</html>"));
        assertTrue(AnswerAIResultPolicy.isBlockedPage("请完成验证后继续"));
        assertTrue(AnswerAIResultPolicy.isBlockedPage("redirect to wappass.baidu.com"));
        assertFalse(AnswerAIResultPolicy.isBlockedPage("<html>北京是首都</html>"));
        assertFalse(AnswerAIResultPolicy.isBlockedPage(null));
        assertFalse(AnswerAIResultPolicy.isBlockedPage(""));
    }

    @Test
    public void safeLogRedactsSecretAndTruncates() throws Exception {
        assertEquals("token=***", AnswerAIResultPolicy.safeLog("token=sk-123", "sk-123", 100));
        assertEquals("url?key=***&x=1", AnswerAIResultPolicy.safeLog("url?key=abc123&x=1", "zzz", 100));
        assertEquals("Authorization: Bearer ***",
                AnswerAIResultPolicy.safeLog("Authorization: Bearer abc.def.ghi", "", 100));
        String out = AnswerAIResultPolicy.safeLog("0123456789", "", 4);
        assertEquals("0123...", out);
        assertEquals("", AnswerAIResultPolicy.safeLog(null, "k", 10));
    }
}
