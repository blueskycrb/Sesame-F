package io.github.daqinshihuang.sesame.model.normal.answerAI;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 「AI答」通道编排与熔断：决定一道题按什么顺序尝试「题库 → 缓存 → AI → 百度 → 首个选项」，
 * 并在 AI 连续失败/鉴权失败后短路 AI 通道一段时间。
 *
 * <p>现状问题（answerAI/ 模块）：
 * <ul>
 *   <li>{@link AnswerAI#getAnswer(String, List)} 固定顺序是「AI → 百度 → 首个选项 → 题库纠错」：
 *       明明题库里已有服务端回传的正确答案，仍要先花一次 AI token 再搜一次百度，最后才被题库覆盖；</li>
 *   <li>AI 不可用（令牌错、地址错、持续超时）时，每一题都要重新等满 180s 读超时 + 重试，
 *       再降级到百度，多个答题任务（新村/庄园/海洋/运动）叠加后整轮被拖死；</li>
 *   <li>没有熔断状态：无法区分「偶发一次超时」与「令牌已失效/网关已挂」，也不存在冷却后半开试探；</li>
 *   <li>自定义/通义/Gemini 三个通道共用同一套逻辑，没有统一的 provider key 用于计数与隔离。</li>
 * </ul>
 *
 * <p>本类只做纯逻辑：{@link #plan} 无状态；熔断状态按 provider key 隔离保存在内存中，
 * 所有判定显式传入毫秒时间戳，便于测试。无 Android / Xposed 依赖，线程安全。
 */
public final class AnswerAIProviderRouter {

    /** 答题通道。 */
    public enum Channel {
        /** 服务端回传的题库答案（{@code TokenConfig.getAnswer}），最可信。 */
        LIBRARY,
        /** 本地题目答案缓存。 */
        CACHE,
        /** 已配置的 AI 提供商。 */
        AI,
        /** 百度搜索兜底。 */
        BAIDU,
        /** 最后一个选项兜底。 */
        FIRST_OPTION
    }

    /** 熔断状态。 */
    public enum CircuitState {
        /** 正常放行。 */
        CLOSED,
        /** 熔断中，直接跳过该通道。 */
        OPEN,
        /** 冷却结束，允许一次试探请求。 */
        HALF_OPEN
    }

    /** 默认连续失败阈值：3 次。 */
    public static final int DEFAULT_FAILURE_THRESHOLD = 3;
    /** 默认熔断冷却：60 秒。 */
    public static final long DEFAULT_COOLDOWN_MS = 60_000L;
    /** 鉴权失败/请求非法后的冷却：5 分钟（等用户改配置，避免反复打错令牌）。 */
    public static final long AUTH_COOLDOWN_MS = 5L * 60L * 1000L;

    private static final class Entry {
        int consecutiveFailures;
        long openUntil;
        boolean probeInFlight;
    }

    private final int failureThreshold;
    private final long cooldownMs;
    private final long authCooldownMs;
    private final Map<String, Entry> entries = new HashMap<>();

    public AnswerAIProviderRouter() {
        this(DEFAULT_FAILURE_THRESHOLD, DEFAULT_COOLDOWN_MS, AUTH_COOLDOWN_MS);
    }

    public AnswerAIProviderRouter(int failureThreshold, long cooldownMs, long authCooldownMs) {
        this.failureThreshold = Math.max(1, failureThreshold);
        this.cooldownMs = Math.max(1L, cooldownMs);
        this.authCooldownMs = Math.max(1L, authCooldownMs);
    }

    /** provider 选择值（与配置页 {@code aiProvider} 的 0/1/2 对应）转 provider key。 */
    public static String providerKey(int providerChoice) {
        if (providerChoice == 1) {
            return "tongyi";
        }
        if (providerChoice == 2) {
            return "gemini";
        }
        return "custom";
    }

    /**
     * 无状态编排：按「题库 → 缓存 → AI → 百度 → 首个选项」生成本次答题的通道顺序。
     *
     * @param libraryHit 题库命中且答案在选项内
     * @param cacheHit   缓存命中且答案在选项内
     * @param aiUsable   已启用、已配置且未被熔断
     * @param baiduUsable 允许使用百度兜底
     */
    public static List<Channel> plan(boolean libraryHit, boolean cacheHit,
                                     boolean aiUsable, boolean baiduUsable) {
        List<Channel> out = new ArrayList<>(5);
        if (libraryHit) {
            out.add(Channel.LIBRARY);
        }
        if (cacheHit) {
            out.add(Channel.CACHE);
        }
        if (aiUsable) {
            out.add(Channel.AI);
        }
        if (baiduUsable) {
            out.add(Channel.BAIDU);
        }
        out.add(Channel.FIRST_OPTION);
        return Collections.unmodifiableList(out);
    }

    /**
     * 该 provider 当前是否允许发请求。OPEN 状态直接 false；冷却结束后进入 HALF_OPEN，
     * 放行一次试探并标记 probeInFlight。
     */
    public synchronized boolean allows(String provider, long nowMillis) {
        Entry e = entries.get(norm(provider));
        if (e == null || e.openUntil <= 0L) {
            return true;
        }
        if (nowMillis < e.openUntil) {
            return false;
        }
        e.probeInFlight = true;
        return true;
    }

    /** 记录一次 provider 实际结果，用于累计失败与开/关熔断。 */
    public synchronized void record(String provider, AnswerAIResultPolicy.Outcome outcome, long nowMillis) {
        String key = norm(provider);
        Entry e = entries.get(key);
        if (e == null) {
            e = new Entry();
            entries.put(key, e);
        }
        AnswerAIResultPolicy.Outcome o = outcome == null ? AnswerAIResultPolicy.Outcome.UNKNOWN : outcome;
        if (o == AnswerAIResultPolicy.Outcome.SUCCESS) {
            e.consecutiveFailures = 0;
            e.openUntil = 0L;
            e.probeInFlight = false;
            return;
        }
        e.consecutiveFailures++;
        boolean authFailure = AnswerAIResultPolicy.shouldDisableProvider(o);
        if (authFailure || e.probeInFlight || e.consecutiveFailures >= failureThreshold) {
            e.openUntil = nowMillis + (authFailure ? authCooldownMs : cooldownMs);
            e.consecutiveFailures = 0;
            e.probeInFlight = false;
        }
    }

    /** 当前状态（只读，不改变 probe 标记）。 */
    public synchronized CircuitState state(String provider, long nowMillis) {
        Entry e = entries.get(norm(provider));
        if (e == null || e.openUntil <= 0L) {
            return CircuitState.CLOSED;
        }
        return nowMillis < e.openUntil ? CircuitState.OPEN : CircuitState.HALF_OPEN;
    }

    /** 立即熔断（例如用户主动切换配置/测试连接明确鉴权失败时）。 */
    public synchronized void forceOpen(String provider, long nowMillis) {
        Entry e = entries.get(norm(provider));
        if (e == null) {
            e = new Entry();
            entries.put(norm(provider), e);
        }
        e.openUntil = nowMillis + cooldownMs;
        e.consecutiveFailures = 0;
        e.probeInFlight = false;
    }

    /** 清零某个 provider 的熔断状态（用户保存新配置后调用）。 */
    public synchronized void reset(String provider) {
        entries.remove(norm(provider));
    }

    /** 清空全部熔断状态。 */
    public synchronized void resetAll() {
        entries.clear();
    }

    private static String norm(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }
}
