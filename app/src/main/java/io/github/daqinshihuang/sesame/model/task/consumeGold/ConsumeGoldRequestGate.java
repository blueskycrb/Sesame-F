package io.github.daqinshihuang.sesame.model.task.consumeGold;

import org.json.JSONObject;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionPacer;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberLoopGuard;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberRequestGate;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 消费金（consumeGold）统一请求闸门。
 *
 * <p>此前消费金 7 个接口（9 个请求方法：5 个任务场景列表 + 报名/提交/领奖三种 trigger + 签到日历/
 * 开箱 + 首页 + 投币抽奖 + 广告回执）全直连 {@code ApplicationHook.requestString}，既无每日预算
 * 也无单轮节拍。任务场景逐任务触发、报名后固定 {@code Thread.sleep(1000L)}、投币抽奖最多 20 连发，
 * 命中风控（1009）或服务端上限后仍按 6 小时轮次反复重撞；只有 {@code riskBlocked} 布尔在轮内兜底。
 *
 * <p>本闸门把整包消费金 RPC（{@link ConsumeGoldRpcCall} 9 个方法）纳入：
 * <ul>
 *   <li>每日预算：按接口路径（+ triggerAction / taskSceneCode）映射到 {@code MemberActionBudget} 的
 *       消费金分类（{@code cg.*}），落盘 {@code consume_gold_daily_budget.json}；</li>
 *   <li>节拍：最小间隔 500ms + 250ms 稳定抖动；报名后 1000ms 停留由 {@link #pause(long)} 补足；</li>
 *   <li>循环守卫：单轮 300 次请求上限、同 key 尝试上限（投币抽奖同一 key 最多 30 次、任务列表 12 次、
 *       其它按 taskId/outBizNo 粒度默认 6 次）；</li>
 *   <li>熔断：连续 3 次失败、风控（1009/操作频繁）、繁忙（102）、终态（参数非法/活动结束/未开通）、
 *       不支持 RPC（400000040）立即停本轮；</li>
 *   <li>结果分级：复用共享 {@link MemberResultPolicy}；单任务上限（已达上限/已领取/今日已满）按已完成
 *       收尾、不熔断整轮——同一轮还有其它任务与首页抽奖；{@code serverGuardReplay} 本地冷却回放
 *       豁免为 {@code ALREADY_DONE}。</li>
 * </ul>
 *
 * <p>用法：每轮入口（{@link ConsumeGold#run()}）调 {@link #beginRound()}；RPC 前
 * {@link #allow(String, String)}；RPC 后 {@link #record(String)}；循环里用 {@link #isStopped()} 提前退出。
 */
public final class ConsumeGoldRequestGate {

    /** 单轮最多请求次数（覆盖 5 个任务场景列表 + 逐任务触发 + 20 连投币抽奖 + 广告回执）。 */
    private static final int MAX_ROUND_REQUESTS = 300;
    /** 最小请求间隔（毫秒）。 */
    private static final long MIN_INTERVAL_MS = 500L;
    /** 抖动幅度（毫秒）：稳定伪随机，避免机械固定节奏。 */
    private static final long JITTER_MS = 250L;
    /** 连续失败熔断阈值。 */
    private static final int MAX_CONSECUTIVE_FAILURES = 3;
    /** 同 key 单轮最多尝试次数（默认值；分类放宽/收紧见 {@link #maxAttemptsFor(String)}）。 */
    private static final int DEFAULT_MAX_ATTEMPTS_PER_KEY = 6;

    /** 全局闸门：单进程单实例，跨轮由 {@link #beginRound()} 重置。 */
    private static final MemberRequestGate GATE = new MemberRequestGate(
            "consumeGold",
            new MemberActionPacer(MAX_ROUND_REQUESTS, MIN_INTERVAL_MS, JITTER_MS, MAX_CONSECUTIVE_FAILURES),
            new MemberLoopGuard(MAX_ROUND_REQUESTS, 16, DEFAULT_MAX_ATTEMPTS_PER_KEY,
                    MAX_CONSECUTIVE_FAILURES, 3),
            ConsumeGoldBudget::consume);

    private ConsumeGoldRequestGate() {
    }

    /** 每轮开头调用：重置节拍与守卫，并校验业务日预算。 */
    public static void beginRound() {
        GATE.beginRound();
        ConsumeGoldBudget.roll();
    }

    /** 当前是否已熔断（风控 / 繁忙 / 终态 / 不支持 / 连续失败 / 单轮预算耗尽）。 */
    public static boolean isStopped() {
        return GATE.isStopped();
    }

    /**
     * 请求前门控：未熔断 + 同 key 本轮尝试未超上限 + 对应分类每日预算未超限。
     *
     * @param key      RPC 路径 + 关键参数（taskSceneCode / taskId / outBizNo 等）
     * @param category {@code MemberActionBudget.CAT_CG_*} 分类
     */
    public static boolean allow(String key, String category) {
        return !GATE.isStopped()
                && GATE.tryRequest(key, maxAttemptsFor(category))
                && GATE.consumeBudget(category);
    }

    /**
     * 同 key 单轮尝试上限：投币抽奖请求体只有随机 traceId，同 key 最多打到 20 连上限，放宽到 30；
     * 任务列表同一场景每轮要复核两轮，放宽到 12；任务触发按 taskId、广告回执按 outBizNo 归 key，默认 6。
     */
    static int maxAttemptsFor(String category) {
        if (MemberActionBudget.CAT_CG_PROMO.equals(category)) {
            return 30;
        }
        if (MemberActionBudget.CAT_CG_TASK.equals(category)) {
            return 12;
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
     * 消费金响应分级：复用共享 {@link MemberResultPolicy#classify(JSONObject)}。
     *
     * <p>单任务上限（已达上限/已领取/今日已满）按已完成收尾、不熔断整轮——同一轮还要继续其它任务
     * 与首页投币；ServerGuard 本地冷却回放豁免为已完成。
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
        // 消费金的任务配额是逐任务/逐场景的：命中上限只停该项，不熔断整轮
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
     * 兼容原报名成功后的 1000ms 停留：先走统一节拍，再补足原间隔；已熔断时立即返回，
     * 避免熔断后仍空等。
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
