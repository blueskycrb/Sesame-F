package io.github.daqinshihuang.sesame.model.task.rewardSupport;

import java.util.Locale;

import org.json.JSONObject;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionPacer;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberLoopGuard;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberRequestGate;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 奖励任务（{@code rewardSupport/IsolatedRewardTask} 与 {@code dailyCash/DailyCash}）统一请求闸门。
 *
 * <p>IsolatedRewardTask 的 {@code Run.query/onceToday} 是所有孤立奖励任务（含天天赚现金）共用的
 * 查询入口，此前只有每轮最多 6 次、1500ms 固定间隔与 {@code error=1009} 的 24 小时暂停；
 * DailyCash 另有签到日历、累计收益、签到、满额领取与调试探针共 3 处直连 {@code requestString}。
 * 一旦命中风控（1009 / CAPTCHA_BLOCK）或服务端上限，后续子任务与探针仍会继续打。
 *
 * <p>本闸门把上述请求（经 {@link RewardSupportRpcCall} 统一入口）纳入：
 * <ul>
 *   <li>每日预算：按请求路径映射到 {@code MemberActionBudget} 的 {@code reward.*} 分类，
 *       落盘 {@code reward_support_daily_budget.json}；</li>
 *   <li>节拍：最小间隔 800ms + 200ms 稳定抖动；原 1500ms 自控间隔由 {@link #pause(long)} 补足；</li>
 *   <li>循环守卫：单轮 30 次请求上限（覆盖一次 execute 的签到/收益/领取/探针）、同 key 按分类限次；</li>
 *   <li>熔断：连续 3 次失败、风控（1009 / 验证后继续 / 操作频繁）、繁忙（102）、
 *       终态（参数非法 / 活动结束 / 未开通）、不支持 RPC（400000040）立即停本轮；</li>
 *   <li>结果分级：委托共享 {@link MemberResultPolicy}（识别 error/resultCode/desc/success），
 *       单任务上限与「今日已领」按已完成收尾、不熔断整轮；{@code serverGuardReplay} 本地冷却回放
 *       豁免为 {@code ALREADY_DONE}。</li>
 * </ul>
 *
 * <p>用法：{@link IsolatedRewardTask#run()} 入口调 {@link #beginRound()}；
 * RPC 前 {@link #allow(String, String)}；RPC 后 {@link #record(String)}；循环里用 {@link #isStopped()} 退出。
 */
public final class RewardSupportRequestGate {

    /** 单轮最多请求次数（一次 execute：签到日历/收益/签到/领取 + 调试探针 12 个方法）。 */
    private static final int MAX_ROUND_REQUESTS = 30;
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
            "rewardSupport",
            new MemberActionPacer(MAX_ROUND_REQUESTS, MIN_INTERVAL_MS, JITTER_MS, MAX_CONSECUTIVE_FAILURES),
            new MemberLoopGuard(MAX_ROUND_REQUESTS, 12, DEFAULT_MAX_ATTEMPTS_PER_KEY,
                    MAX_CONSECUTIVE_FAILURES, 3),
            RewardSupportBudget::consume,
            null,
            // 好运卡的状态查询与任务列表是模块唯一入口：被预算拦下时 execute() 读不到任何数据，
            // 整轮 0 秒结束（与「包裹游历」「天天赚现金」共用 reward.query 分类，不能整类豁免）。
            new java.util.HashSet<>(java.util.Arrays.asList(
                    "com.alipay.pcreditcardweb.activity.LuckCard.consult",
                    "com.alipay.pcreditcardweb.activity.LuckCard.queryTaskList")));

    private RewardSupportRequestGate() {
    }

    /** 显式开轮：重置节拍与守卫，并校验业务日预算。 */
    public static void beginRound() {
        GATE.beginRound();
        RewardSupportBudget.roll();
    }

    /** 当前是否已熔断（风控 / 繁忙 / 终态 / 不支持 / 连续失败 / 单轮预算耗尽）。 */
    public static boolean isStopped() {
        return GATE.isStopped();
    }

    /**
     * 请求前门控：未熔断 + 同 key 本轮尝试未超上限 + 对应分类每日预算未超限。
     *
     * @param key      RPC 路径 + 关键参数（activityId / taskCode 等）
     * @param category {@code MemberActionBudget.CAT_REWARD_*} 分类
     */
    public static boolean allow(String key, String category) {
        if (GATE.isStopped()) {
            return false;
        }
        return GATE.tryRequest(key, maxAttemptsFor(category))
                && (GATE.isCore(key, category) || GATE.consumeBudget(category));
    }

    /**
     * 同 key 单轮尝试上限：通用查询最宽；探针每个方法每天只跑一次；签到/领取最紧。
     */
    static int maxAttemptsFor(String category) {
        if (MemberActionBudget.CAT_REWARD_QUERY.equals(category)) {
            return 12;
        }
        if (MemberActionBudget.CAT_REWARD_CASH_PROBE.equals(category)) {
            return 4;
        }
        if (MemberActionBudget.CAT_REWARD_CASH_STATUS.equals(category)
                || MemberActionBudget.CAT_REWARD_CASH_BENEFIT.equals(category)) {
            return 6;
        }
        if (MemberActionBudget.CAT_REWARD_CASH_SIGN.equals(category)
                || MemberActionBudget.CAT_REWARD_CASH_RECEIVE.equals(category)) {
            return 3;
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
     * 奖励任务响应分级：委托共享 {@link MemberResultPolicy}；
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
        // 原 IsolatedRewardTask：errorMessage 为「访问被拒绝」同样按 1009 风控暂停 24 小时
        if (jo.optString("errorMessage", "").contains("访问被拒绝")) {
            return MemberResultPolicy.Outcome.RISK_CONTROL;
        }
        MemberResultPolicy.Outcome shared = MemberResultPolicy.classify(jo);
        if (shared == MemberResultPolicy.Outcome.QUOTA_LIMIT) {
            return MemberResultPolicy.Outcome.ALREADY_DONE;
        }
        // CAPTCHA_BLOCK 是天天赚现金单个签到接口的安全校验拦截：只跳过该签到并推到次日，
        // 不熔断整轮（同一轮还要继续查累计收益与满额领取）
        if ("CAPTCHA_BLOCK".equalsIgnoreCase(jo.optString("resultCode", "").trim())
                || "CAPTCHA_BLOCK".equalsIgnoreCase(jo.optString("code", "").trim())) {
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
     * 兼容原调用点的业务等待（原 IsolatedRewardTask 1500ms / DailyCash 探针间隔）：
     * 先走统一节拍，再补足更大的间隔；已熔断时立即返回。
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
