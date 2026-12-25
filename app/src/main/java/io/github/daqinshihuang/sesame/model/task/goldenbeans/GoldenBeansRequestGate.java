package io.github.daqinshihuang.sesame.model.task.goldenbeans;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionPacer;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberLoopGuard;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberRequestGate;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 金豆夺宝（goldenbeans）统一请求闸门。
 *
 * <p>此前金豆模块的节奏完全靠调用点的 {@code GoldenBeansSupport.pause(interval)}（固定
 * {@code Thread.sleep(max(interval, 200))}）：没有每日上限、没有单轮请求预算、没有连续失败/风控熔断，
 * 服务器回 1009、102、次数上限后循环仍按原节奏空打。
 *
 * <p>本闸门把整包 RPC（{@code goldenbeansRpcCall.request} / {@code doFarmTask}）统一纳入：
 * <ul>
 *   <li>每日预算：按 RPC 方法映射到 {@code MemberActionBudget} 的金豆分类（{@code gb.*}），
 *       落盘 {@code goldenbeans_daily_budget.json}；</li>
 *   <li>节拍：最小间隔 500ms + 300ms 稳定抖动；用户配置更大的 {@code executeInterval} 由
 *       {@link #pause(int)} 补足；</li>
 *   <li>循环守卫：单轮 120 次请求上限、同 key 尝试上限（读类放宽/动作类收紧）、任务了多轮无进展退出；</li>
 *   <li>熔断：连续 3 次失败、风控（1009）、次数上限、繁忙（102）、终态失败时立即停；</li>
 *   <li>结果分级：复用 {@link MemberResultPolicy}，空响应/非 JSON 按可重试/未知登记。</li>
 * </ul>
 *
 * <p>用法：每轮入口（{@code goldenbeans.run()}）调 {@link #beginRound()}；请求前
 * {@link #allow(String, String)}；请求后 {@link #record(String)}；循环里用 {@link #isStopped()} 提前退出。
 */
public final class GoldenBeansRequestGate {

    /** 单轮最多请求次数（覆盖两入口、任务列表、乐园、矿工、换豆与商城）。 */
    private static final int MAX_ROUND_REQUESTS = 120;
    /** 最小请求间隔（毫秒）：与执行间隔默认值 500ms 对齐。 */
    private static final long MIN_INTERVAL_MS = 500L;
    /** 抖动幅度（毫秒）：稳定伪随机，避免机械固定节奏。 */
    private static final long JITTER_MS = 300L;
    /** 连续失败熔断阈值。 */
    private static final int MAX_CONSECUTIVE_FAILURES = 3;
    /** 同 key 单轮最多尝试次数（读写类默认值；具体见 {@link #maxAttemptsFor(String)}）。 */
    private static final int DEFAULT_MAX_ATTEMPTS_PER_KEY = 8;

    /** 全局闸门：单进程单实例，跨轮由 {@link #beginRound()} 重置。 */
    private static final MemberRequestGate GATE = new MemberRequestGate(
            "goldenBeans",
            new MemberActionPacer(MAX_ROUND_REQUESTS, MIN_INTERVAL_MS, JITTER_MS, MAX_CONSECUTIVE_FAILURES),
            new MemberLoopGuard(MAX_ROUND_REQUESTS, 12, DEFAULT_MAX_ATTEMPTS_PER_KEY, MAX_CONSECUTIVE_FAILURES, 3),
            GoldenBeansBudget::consume);

    private GoldenBeansRequestGate() {
    }

    /** 每轮开头调用：重置节拍与守卫，并校验业务日预算。 */
    public static void beginRound() {
        GATE.beginRound();
        GoldenBeansBudget.roll();
    }

    /** 当前是否已熔断（风控 / 上限 / 连续失败 / 单轮预算耗尽）。 */
    public static boolean isStopped() {
        return GATE.isStopped();
    }

    /**
     * 请求前门控：未熔断 + 同 key 本轮尝试未超上限 + 对应分类每日预算未超限。
     *
     * @param key      RPC 方法 + 关键参数（如 taskId / signKey / spuId），用于单轮尝试上限
     * @param category {@code MemberActionBudget.CAT_GB_*} 分类
     */
    public static boolean allow(String key, String category) {
        return !GATE.isStopped()
                && GATE.tryRequest(key, maxAttemptsFor(category))
                && GATE.consumeBudget(category);
    }

    /**
     * 同 key 单轮尝试上限：读类接口（主页/同步/任务列表探针、翻页、乐园查询）允许多次，
     * 动作类（签到/弹窗/换豆/商城兑换）收紧，防止失败后同轮反复打同一请求。
     *
     * <p>不能简单统一为 3 次：{@code TaskAttemptPolicy} 的列表探针会在同一轮里对同一任务
     * 重拉任务列表最多 10 轮、多档任务对同一 taskId 连续提交多档，都会共用同一个 key。
     */
    static int maxAttemptsFor(String category) {
        if (MemberActionBudget.CAT_GB_HOME.equals(category)) {
            return MAX_ROUND_REQUESTS;
        }
        if (MemberActionBudget.CAT_GB_TASK.equals(category)) {
            return 60;
        }
        if (MemberActionBudget.CAT_GB_GAME.equals(category)) {
            return 40;
        }
        if (MemberActionBudget.CAT_GB_MINER.equals(category)) {
            return 40;
        }
        if (MemberActionBudget.CAT_GB_MALL_QUERY.equals(category)) {
            return 40;
        }
        if (MemberActionBudget.CAT_GB_MALL_ACTION.equals(category)) {
            return 16;
        }
        return DEFAULT_MAX_ATTEMPTS_PER_KEY;
    }

    /** 登记一次响应文本：按 JSON 分级驱动熔断；空响应按可重试。 */
    public static void record(String raw) {
        GATE.recordText(raw);
    }

    /** 登记一次请求异常（网络 / 超时 / 解析失败等）：按可重试登记，连续异常同样熔断。 */
    public static void recordFailure() {
        GATE.record(MemberResultPolicy.Outcome.RETRYABLE);
    }

    /** 等待到下一次可请求（统一节拍）；已熔断时不等待。 */
    public static void sleep() {
        GATE.sleep();
    }

    /**
     * 兼容原 {@code GoldenBeansSupport.pause(interval)}：先走统一节拍，再补足用户配置的更长间隔。
     * 已熔断时立即返回，避免熔断后仍空等。
     */
    public static void pause(int interval) {
        if (GATE.isStopped()) {
            return;
        }
        long start = System.currentTimeMillis();
        GATE.sleep();
        long min = Math.max(interval, 500);
        long spent = System.currentTimeMillis() - start;
        if (spent < min) {
            TimeUtil.sleep(min - spent);
        }
    }

    /** 熔断原因（日志用）：节拍器原因 / 循环守卫原因。 */
    public static String stopDetail() {
        return GATE.pacerStopReason() + "/" + GATE.guardStopReason();
    }
}
