package io.github.daqinshihuang.sesame.model.task.videoRewards;

import org.json.JSONObject;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionPacer;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberLoopGuard;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberRequestGate;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 视频红包（{@code videoRewards/VideoRewards}）统一请求闸门。
 *
 * <p>视频红包的钱包查询（{@code alipay.content.interact.task.wallet.v2}）与预约
 * （{@code alipay.content.interact.task.reserve}）此前经 {@code VideoRewardsRpcCall} 直连
 * {@code ApplicationHook.requestString}：只有 6 小时间隔与单次 error=1009 的 24 小时暂停，
 * 无每日预算、无统一节拍、无连续失败熔断。
 *
 * <p>本闸门把上述请求（经 {@link VideoRewardsRpcCall} 统一入口）纳入：
 * <ul>
 *   <li>每日预算：钱包查询 / 预约按 {@code MemberActionBudget} 的 {@code video.*} 分类落盘
 *       {@code video_rewards_daily_budget.json}；</li>
 *   <li>节拍：最小间隔 500ms + 250ms 稳定抖动；</li>
 *   <li>循环守卫：单轮 30 次请求上限、同 key 按分类限次（钱包查询 4、预约 3）；</li>
 *   <li>熔断：连续 3 次失败、风控（1009 / 验证后继续 / 操作频繁）、繁忙（102）、
 *       终态（参数非法 / 活动结束 / 未开通）、不支持 RPC（400000040）立即停本轮；</li>
 *   <li>结果分级：委托共享 {@link MemberResultPolicy}；已领完 / 已达上限按已完成收尾、
 *       不熔断整轮；{@code serverGuardReplay} 本地冷却回放豁免为 {@code ALREADY_DONE}。</li>
 * </ul>
 *
 * <p>用法：{@link VideoRewards#run()} 入口调 {@link #beginRound()}；RPC 前 {@link #allow(String, String)}；
 * RPC 后 {@link #record(String)}；步骤间用 {@link #isStopped()} 退出。
 */
public final class VideoRewardsRequestGate {

    /** 单轮最多请求次数（一次 run 最多钱包查询 + 预约）。 */
    private static final int MAX_ROUND_REQUESTS = 30;
    /** 最小请求间隔（毫秒）。 */
    private static final long MIN_INTERVAL_MS = 500L;
    /** 抖动幅度（毫秒）：稳定伪随机，避免机械固定节奏。 */
    private static final long JITTER_MS = 250L;
    /** 连续失败熔断阈值。 */
    private static final int MAX_CONSECUTIVE_FAILURES = 3;
    /** 同 key 单轮最多尝试次数（默认值；分类放宽/收紧见 {@link #maxAttemptsFor(String)}）。 */
    private static final int DEFAULT_MAX_ATTEMPTS_PER_KEY = 6;

    /** 全局闸门：单进程单实例，每轮由 {@link #beginRound()} 重置。 */
    private static final MemberRequestGate GATE = new MemberRequestGate(
            "videoRewards",
            new MemberActionPacer(MAX_ROUND_REQUESTS, MIN_INTERVAL_MS, JITTER_MS, MAX_CONSECUTIVE_FAILURES),
            new MemberLoopGuard(MAX_ROUND_REQUESTS, 12, DEFAULT_MAX_ATTEMPTS_PER_KEY,
                    MAX_CONSECUTIVE_FAILURES, 3),
            VideoRewardsBudget::consume);

    private VideoRewardsRequestGate() {
    }

    /** 显式开轮：重置节拍与守卫，并校验业务日预算。 */
    public static void beginRound() {
        GATE.beginRound();
        VideoRewardsBudget.roll();
    }

    /** 当前是否已熔断（风控 / 繁忙 / 终态 / 不支持 / 连续失败 / 单轮预算耗尽）。 */
    public static boolean isStopped() {
        return GATE.isStopped();
    }

    /**
     * 请求前门控：未熔断 + 同 key 本轮尝试未超上限 + 对应分类每日预算未超限。
     *
     * @param key      RPC 路径 + 关键参数（walletTab / taskType 等）
     * @param category {@code MemberActionBudget.CAT_VR_*} 分类
     */
    public static boolean allow(String key, String category) {
        if (GATE.isStopped()) {
            return false;
        }
        return GATE.tryRequest(key, maxAttemptsFor(category)) && GATE.consumeBudget(category);
    }

    /** 同 key 单轮尝试上限：钱包查询次之，预约收紧，其它默认。 */
    static int maxAttemptsFor(String category) {
        if (MemberActionBudget.CAT_VR_WALLET.equals(category)) {
            return 4;
        }
        if (MemberActionBudget.CAT_VR_RESERVE.equals(category)) {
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
     * 视频红包响应分级：委托共享 {@link MemberResultPolicy}；
     * 单任务上限 / 已领完只停该项，按已完成收尾、不熔断整轮。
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

    /** 业务等待：先走统一节拍，再补足更大间隔；已熔断时立即返回。 */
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
