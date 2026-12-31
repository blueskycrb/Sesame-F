package io.github.daqinshihuang.sesame.model.task.sesameTree;

import org.json.JSONObject;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionPacer;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberLoopGuard;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberRequestGate;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 芝麻树统一请求闸门：上游新增模块的 5 个接口（主页 / 任务列表 / 任务提交 / 任务领奖 / 净化点击）
 * 原先直连 {@code ApplicationHook.requestString}，既无量节拍也无预算，自动净化单轮可连点 100 次。
 * 这里把它纳入与本仓库其它模块一致的治理：每日预算 + 统一节拍 + 循环守卫 + 失败熔断 + 结果分级。
 */
public final class SesameTreeRequestGate {

    /** 单轮最多请求次数（任务提交/领奖逐个 + 净化点击）。 */
    private static final int MAX_ROUND_REQUESTS = 120;
    /** 最小请求间隔（毫秒）。 */
    private static final long MIN_INTERVAL_MS = 500L;
    /** 抖动幅度（毫秒）：稳定伪随机，避免机械固定节奏。 */
    private static final long JITTER_MS = 250L;
    /** 连续失败熔断阈值。 */
    private static final int MAX_CONSECUTIVE_FAILURES = 3;
    /** 同 key 单轮最多尝试次数。 */
    private static final int DEFAULT_MAX_ATTEMPTS_PER_KEY = 6;

    private static final MemberRequestGate GATE = new MemberRequestGate(
            "sesameTree",
            new MemberActionPacer(MAX_ROUND_REQUESTS, MIN_INTERVAL_MS, JITTER_MS, MAX_CONSECUTIVE_FAILURES),
            new MemberLoopGuard(MAX_ROUND_REQUESTS, 16, DEFAULT_MAX_ATTEMPTS_PER_KEY,
                    MAX_CONSECUTIVE_FAILURES, 3),
            SesameTreeBudget::consume);

    private SesameTreeRequestGate() {
    }

    /** 每轮开头调用：重置节拍与守卫，并校验业务日预算。 */
    public static void beginRound() {
        GATE.beginRound();
        SesameTreeBudget.roll();
    }

    /** 当前是否已熔断（风控 / 繁忙 / 终态 / 连续失败 / 单轮预算耗尽）。 */
    public static boolean isStopped() {
        return GATE.isStopped();
    }

    /**
     * 请求前门控：未熔断 + 同 key 本轮尝试未超上限 + 对应分类每日预算未超限。
     *
     * @param key      RPC 路径 + 操作名（taskId / treeCode 等）
     * @param category {@code MemberActionBudget.CAT_SESAME_*} 分类
     */
    public static boolean allow(String key, String category) {
        return !GATE.isStopped()
                && GATE.tryRequest(key, maxAttemptsFor(category))
                && GATE.consumeBudget(category);
    }

    /** 同 key 单轮尝试上限：查询与任务最宽，净化点击按每日预算放宽到同一上限。 */
    static int maxAttemptsFor(String category) {
        if (MemberActionBudget.CAT_SESAME_TASK.equals(category)) {
            return 30;
        }
        if (MemberActionBudget.CAT_SESAME_CLAIM.equals(category)) {
            return 30;
        }
        if (MemberActionBudget.CAT_SESAME_TREE.equals(category)) {
            // 净化点击是同一个 key 连点：上限必须覆盖每日额度，否则会被按 key 限次提前截断
            return MAX_ROUND_REQUESTS;
        }
        return DEFAULT_MAX_ATTEMPTS_PER_KEY;
    }

    /** 登记一次响应文本：解析后分级；空响应按可重试。 */
    public static void record(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            GATE.record(MemberResultPolicy.Outcome.RETRYABLE);
            return;
        }
        try {
            GATE.record(classify(new JSONObject(raw)));
        } catch (Throwable t) {
            GATE.record(MemberResultPolicy.Outcome.UNKNOWN);
        }
    }

    /** 登记一次请求异常（网络 / 超时 / 解析失败等）：按可重试登记，连续异常同样熔断。 */
    public static void recordFailure() {
        GATE.record(MemberResultPolicy.Outcome.RETRYABLE);
    }

    /** 结果分级：委托共享策略，本地无额外业务口径。 */
    static MemberResultPolicy.Outcome classify(JSONObject jo) {
        if (jo == null) {
            return MemberResultPolicy.Outcome.UNKNOWN;
        }
        return MemberResultPolicy.classify(jo);
    }

    /** 等待到下一次可请求（统一节拍）；已熔断时不等待。 */
    public static void sleep() {
        GATE.sleep();
    }

    /** 兼容原调用点的业务等待：先走统一节拍，再补足更大的停留间隔；已熔断时立即返回。 */
    public static void pause(long interval) {
        if (GATE.isStopped()) {
            return;
        }
        long start = System.currentTimeMillis();
        GATE.sleep();
        long min = Math.max(interval, MIN_INTERVAL_MS);
        long spent = System.currentTimeMillis() - start;
        if (spent < min) {
            TimeUtil.sleep(min - spent);
        }
    }

    /** 熔断原因（日志用）。 */
    public static String stopDetail() {
        return GATE.pacerStopReason() + "/" + GATE.guardStopReason();
    }
}
