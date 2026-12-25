package io.github.daqinshihuang.sesame.model.normal.answerAI;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 「AI答」专项埋点：按通道（题库 / 缓存 / AI / 百度 / 兜底 / 命令）统计
 * 调用次数、成功、失败、跳过与耗时。
 *
 * <p>现状问题（answerAI/ 模块）：{@link AnswerAI#getAnswer(String, List)} 只有
 * 「智能回答 / 百度搜索 / 兜底回答」几行零散日志，无法回答「这道题走了哪个通道、
 * AI 为什么失败、多少题被预算/熔断跳过、AI 一共花了多少毫秒」；接入缓存与熔断后
 * 更需要统一计数出口证明降级确实发生、省下了多少次请求。
 *
 * <p>只做内存计数，不写日志不落盘；调用方按需 {@link #summary()}。
 * 纯逻辑，无 Android / Xposed 依赖，线程安全。
 */
public final class AnswerAIMetrics {

    private static final class Stat {
        int calls;
        int successes;
        int failures;
        int skips;
        long costMs;
    }

    private final Map<String, Stat> stats = new LinkedHashMap<>();
    private final Map<String, Integer> skipReasons = new LinkedHashMap<>();

    private static String norm(String s) {
        return s == null ? "" : s.trim();
    }

    private Stat stat(String phase) {
        String p = norm(phase);
        Stat s = stats.get(p);
        if (s == null) {
            s = new Stat();
            stats.put(p, s);
        }
        return s;
    }

    /** 记录一次实际发起的调用及耗时（成功/失败）。 */
    public synchronized void record(String phase, boolean success, long costMs) {
        Stat s = stat(phase);
        s.calls++;
        if (success) {
            s.successes++;
        } else {
            s.failures++;
        }
        s.costMs += Math.max(0L, costMs);
    }

    /** 按结果分级记录：只有 SUCCESS 计成功；EMPTY/INVALID/异常都计失败。 */
    public synchronized void record(String phase, AnswerAIResultPolicy.Outcome outcome, long costMs) {
        AnswerAIResultPolicy.Outcome o = outcome == null
                ? AnswerAIResultPolicy.Outcome.UNKNOWN : outcome;
        record(phase, AnswerAIResultPolicy.isSuccess(o), costMs);
    }

    /** 记录一次未发请求的跳过（预算耗尽 / 熔断打开 / 空选项等）。 */
    public synchronized void skip(String phase, String reason) {
        Stat s = stat(phase);
        s.skips++;
        String k = norm(phase) + "#" + norm(reason);
        Integer v = skipReasons.get(k);
        skipReasons.put(k, v == null ? 1 : v + 1);
    }

    public synchronized long calls(String phase) {
        Stat s = stats.get(norm(phase));
        return s == null ? 0L : s.calls;
    }

    public synchronized long successes(String phase) {
        Stat s = stats.get(norm(phase));
        return s == null ? 0L : s.successes;
    }

    public synchronized long failures(String phase) {
        Stat s = stats.get(norm(phase));
        return s == null ? 0L : s.failures;
    }

    public synchronized long skips(String phase) {
        Stat s = stats.get(norm(phase));
        return s == null ? 0L : s.skips;
    }

    public synchronized long costMs(String phase) {
        Stat s = stats.get(norm(phase));
        return s == null ? 0L : s.costMs;
    }

    public synchronized int skipReasonCount(String phase, String reason) {
        Integer v = skipReasons.get(norm(phase) + "#" + norm(reason));
        return v == null ? 0 : v;
    }

    /** 成功率（无调用返回 0）。 */
    public synchronized double successRate(String phase) {
        Stat s = stats.get(norm(phase));
        if (s == null || s.calls == 0) {
            return 0d;
        }
        return (double) s.successes / (double) s.calls;
    }

    public synchronized long totalCalls() {
        long total = 0L;
        for (Stat s : stats.values()) {
            total += s.calls;
        }
        return total;
    }

    /** 一行汇总：AI答统计：ai 1次/成功1/失败0/跳过0/320ms；baidu ... */
    public synchronized String summary() {
        if (stats.isEmpty()) {
            return "AI答统计：无数据";
        }
        StringBuilder sb = new StringBuilder("AI答统计：");
        boolean first = true;
        for (Map.Entry<String, Stat> e : stats.entrySet()) {
            if (!first) {
                sb.append("；");
            }
            first = false;
            Stat s = e.getValue();
            sb.append(e.getKey()).append(" ")
                    .append(s.calls).append("次/成功").append(s.successes)
                    .append("/失败").append(s.failures)
                    .append("/跳过").append(s.skips)
                    .append("/").append(s.costMs).append("ms");
        }
        return sb.toString();
    }

    public synchronized void reset() {
        stats.clear();
        skipReasons.clear();
    }
}
