package io.github.daqinshihuang.sesame.model.task.other;

import org.json.JSONObject;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionPacer;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberLoopGuard;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberRequestGate;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 其他任务（{@code other/OtherTask} 好家无忧卡）统一请求闸门。
 *
 * <p>好家无忧卡通过 {@code HaoJiaRpcCall} 直连 {@code alipay.imasp.program.programInvoke}：
 * 签到日历查询、签到、任务列表查询、任务提交 4 个接口，任务列表里逐条任务提交并配固定
 * {@code sleep(1500+随机)} / {@code sleep(browseTime*1000)}；此前无每日预算、无统一节拍、
 * 无连续失败熔断——命中风控或服务端上限后整条循环仍继续打。
 *
 * <p>本闸门把上述请求（经 {@link OtherTaskRpcCall} 统一入口）纳入：
 * <ul>
 *   <li>每日预算：按请求组件（签到查询 / 签到 / 任务查询 / 任务提交）映射到
 *       {@code MemberActionBudget} 的 {@code other.haojia.*} 分类，落盘 {@code other_daily_budget.json}；</li>
 *   <li>节拍：最小间隔 800ms + 200ms 稳定抖动；原 1500ms + 随机与浏览时长停留由 {@link #pause(long)} 补足；</li>
 *   <li>循环守卫：单轮 80 次请求上限（覆盖一次任务列表的逐条提交）、同 key 按分类限次；</li>
 *   <li>熔断：连续 3 次失败、风控（1009 / 验证后继续 / 操作频繁）、繁忙（102）、
 *       终态（参数非法 / 活动结束 / 未开通）、不支持 RPC（400000040）立即停本轮；</li>
 *   <li>结果分级：委托共享 {@link MemberResultPolicy}；单任务上限 / 已领取按已完成收尾、
 *       不熔断整轮；{@code serverGuardReplay} 本地冷却回放豁免为 {@code ALREADY_DONE}。</li>
 * </ul>
 *
 * <p>用法：{@link OtherTask#run()} 入口调 {@link #beginRound()}；RPC 前 {@link #allow(String, String)}；
 * RPC 后 {@link #record(String)}；循环里用 {@link #isStopped()} 退出。
 */
public final class OtherTaskRequestGate {

    /** 单轮最多请求次数（覆盖任务列表逐条提交与浏览停留）。 */
    private static final int MAX_ROUND_REQUESTS = 80;
    /** 最小请求间隔（毫秒）。 */
    private static final long MIN_INTERVAL_MS = 800L;
    /** 抖动幅度（毫秒）：稳定伪随机，避免机械固定节奏。 */
    private static final long JITTER_MS = 200L;
    /** 连续失败熔断阈值。 */
    private static final int MAX_CONSECUTIVE_FAILURES = 3;
    /** 同 key 单轮最多尝试次数（默认值；分类放宽/收紧见 {@link #maxAttemptsFor(String)}）。 */
    private static final int DEFAULT_MAX_ATTEMPTS_PER_KEY = 6;

    /** 全局闸门：单进程单实例，每轮由 {@link #beginRound()} 重置。 */
    private static final MemberRequestGate GATE = new MemberRequestGate(
            "otherTask",
            new MemberActionPacer(MAX_ROUND_REQUESTS, MIN_INTERVAL_MS, JITTER_MS, MAX_CONSECUTIVE_FAILURES),
            new MemberLoopGuard(MAX_ROUND_REQUESTS, 12, DEFAULT_MAX_ATTEMPTS_PER_KEY,
                    MAX_CONSECUTIVE_FAILURES, 3),
            OtherTaskBudget::consume,
            // 签到查询与赚工分查询是模块入口：4 个接口共用同一个 programInvoke 路径，
            // 无法按接口路径区分，只能按这两个只读查询分类豁免每日预算。
            new java.util.HashSet<>(java.util.Arrays.asList(
                    MemberActionBudget.CAT_OTHER_HAOJIA_SIGN_QUERY,
                    MemberActionBudget.CAT_OTHER_JOB_QUERY)),
            null);

    private OtherTaskRequestGate() {
    }

    /** 显式开轮：重置节拍与守卫，并校验业务日预算。 */
    public static void beginRound() {
        GATE.beginRound();
        OtherTaskBudget.roll();
    }

    /** 当前是否已熔断（风控 / 繁忙 / 终态 / 不支持 / 连续失败 / 单轮预算耗尽）。 */
    public static boolean isStopped() {
        return GATE.isStopped();
    }

    /**
     * 请求前门控：未熔断 + 同 key 本轮尝试未超上限 + 对应分类每日预算未超限。
     *
     * @param key      RPC 路径 + 组件/任务码
     * @param category {@code MemberActionBudget.CAT_OTHER_*} 分类
     */
    public static boolean allow(String key, String category) {
        if (GATE.isStopped()) {
            return false;
        }
        return GATE.tryRequest(key, maxAttemptsFor(category))
                && (GATE.isCore(key, category) || GATE.consumeBudget(category));
    }

    /** 同 key 单轮尝试上限：任务提交次之，签到类收紧，其余默认。 */
    static int maxAttemptsFor(String category) {
        if (MemberActionBudget.CAT_OTHER_HAOJIA_TASK_APPLY.equals(category)) {
            return 12;
        }
        if (MemberActionBudget.CAT_OTHER_HAOJIA_SIGN.equals(category)) {
            return 3;
        }
        if (MemberActionBudget.CAT_OTHER_HAOJIA_SIGN_QUERY.equals(category)
                || MemberActionBudget.CAT_OTHER_HAOJIA_TASK_QUERY.equals(category)) {
            return 4;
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

    /** 直接登记一次已解析响应（供已持有 JSONObject 的调用点复用）。 */
    public static void record(JSONObject jo) {
        GATE.record(classify(jo));
    }

    /** 直接按共享结果分级登记。 */
    public static void record(MemberResultPolicy.Outcome outcome) {
        GATE.record(outcome);
    }

    /** 登记一次请求异常（网络 / 超时 / 解析失败等）：按可重试登记，连续异常同样熔断。 */
    public static void recordFailure() {
        GATE.record(MemberResultPolicy.Outcome.RETRYABLE);
    }

    /**
     * 好家无忧卡响应分级：委托共享 {@link MemberResultPolicy}；
     * 单任务上限 / 已领取只停该项，按已完成收尾、不熔断整轮。
     */
    static MemberResultPolicy.Outcome classify(JSONObject jo) {
        if (jo == null) {
            return MemberResultPolicy.Outcome.UNKNOWN;
        }
        // ServerGuard 本地冷却回放：没有真正打到服务端，不得当成一次新的失败去累计熔断
        if (jo.optBoolean("serverGuardReplay", false)) {
            return MemberResultPolicy.Outcome.ALREADY_DONE;
        }
        MemberResultPolicy.Outcome shared = MemberResultPolicy.classify(jo);
        if (shared == MemberResultPolicy.Outcome.QUOTA_LIMIT) {
            return MemberResultPolicy.Outcome.ALREADY_DONE;
        }
        return shared;
    }

    /** 文本形态分级（便于单测）。 */
    static MemberResultPolicy.Outcome classify(String raw) {
        if (raw == null) {
            return MemberResultPolicy.Outcome.UNKNOWN;
        }
        if (raw.trim().isEmpty()) {
            return MemberResultPolicy.Outcome.RETRYABLE;
        }
        try {
            return classify(new JSONObject(raw));
        } catch (Throwable t) {
            return MemberResultPolicy.Outcome.UNKNOWN;
        }
    }

    /** 等待到下一次可请求（统一节拍）；已熔断时不等待。 */
    public static void sleep() {
        GATE.sleep();
    }

    /**
     * 兼容原调用点的业务等待（原任务间 1500ms + 随机与浏览时长停留）：先走统一节拍，
     * 再补足更大的间隔；已熔断时立即返回。
     */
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

    /** 熔断原因（日志用）：节拍器原因 / 循环守卫原因。 */
    public static String stopDetail() {
        return GATE.pacerStopReason() + "/" + GATE.guardStopReason();
    }
}
