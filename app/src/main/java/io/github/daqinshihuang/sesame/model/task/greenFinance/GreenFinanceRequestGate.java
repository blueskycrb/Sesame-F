package io.github.daqinshihuang.sesame.model.task.greenFinance;

import org.json.JSONObject;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionPacer;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberLoopGuard;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberRequestGate;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 绿色经营（greenFinance）统一请求闸门。
 *
 * <p>此前经营只有首页/签到/打卡的轮内快照与业务日标记，请求节奏完全靠调用点自己控制：
 * {@code TimeUtil.sleep(300~1500)} 散落 19 处、金币批量收取/好友巡查按页逐好友发、5 类行为逐条
 * 提交打卡、过期金币最多 3 轮兜底捐助、推广任务逐条报名/完成/领奖，没有每日分类上限、没有单轮
 * 请求预算、没有同 key 尝试上限，也没有按结果的熔断；命中 1009 之前仍会一轮轮空撞。
 *
 * <p>本闸门把整包经营 RPC（{@link GreenFinanceRpcCall} 的每个方法、{@link io.github.daqinshihuang.sesame.model.common.rpcCall.BasePromoTaskRpcCall}
 * 的任务查询/触发/签到触发）统一纳入：
 * <ul>
 *   <li>每日预算：按接口路径映射到 {@code MemberActionBudget} 的经营分类（{@code gf.*}），
 *       落盘 {@code green_finance_daily_budget.json}；</li>
 *   <li>节拍：最小间隔 500ms + 250ms 稳定抖动；调用点原有的停留/间隔由 {@link #pause(long)} 补足；</li>
 *   <li>循环守卫：单轮 600 次请求上限、同 key 尝试上限（好友巡查放宽、首页/评级收紧）；</li>
 *   <li>熔断：连续 3 次失败、风控（1009）、繁忙（102）、终态（未开通/参数非法/活动结束）、
 *       上限（600000027/28/29/31）立即停本轮；</li>
 *   <li>结果分级：沿用 {@link GreenFinanceResultPolicy} 的业务口径（规则检查失败、上限码、风控、
 *       幂等已完成、submitTick 嵌套 result=false 等），映射到共享 {@link MemberResultPolicy.Outcome}
 *       驱动节拍器与守卫。</li>
 * </ul>
 *
 * <p>用法：每轮入口（{@link GreenFinance#run()}）调 {@link #beginRound()}；RPC 前
 * {@link #allow(String, String)}；RPC 后 {@link #record(String)}；循环里用 {@link #isStopped()} 提前退出。
 */
public final class GreenFinanceRequestGate {

    /** 单轮最多请求次数（覆盖首页收取、5 类打卡、好友巡查分页、捐助兜底轮、推广任务逐条）。 */
    private static final int MAX_ROUND_REQUESTS = 600;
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
            "greenFinance",
            new MemberActionPacer(MAX_ROUND_REQUESTS, MIN_INTERVAL_MS, JITTER_MS, MAX_CONSECUTIVE_FAILURES),
            new MemberLoopGuard(MAX_ROUND_REQUESTS, 24, DEFAULT_MAX_ATTEMPTS_PER_KEY,
                    MAX_CONSECUTIVE_FAILURES, 3),
            GreenFinanceBudget::consume);

    private GreenFinanceRequestGate() {
    }

    /** 每轮开头调用：重置节拍与守卫，并校验业务日预算。 */
    public static void beginRound() {
        GATE.beginRound();
        GreenFinanceBudget.roll();
    }

    /** 当前是否已熔断（风控 / 上限 / 繁忙 / 终态 / 连续失败 / 单轮预算耗尽）。 */
    public static boolean isStopped() {
        return GATE.isStopped();
    }

    /**
     * 请求前门控：未熔断 + 同 key 本轮尝试未超上限 + 对应分类每日预算未超限。
     *
     * @param key      RPC 路径 + 关键参数（如 appletId / taskId / sceneId / guestUid）
     * @param category {@code MemberActionBudget.CAT_GF_*} 分类
     */
    public static boolean allow(String key, String category) {
        return !GATE.isStopped()
                && GATE.tryRequest(key, maxAttemptsFor(category))
                && GATE.consumeBudget(category);
    }

    /**
     * 同 key 单轮尝试上限：好友金币巡查（分页 + 逐好友查询 + 收取）最宽；金币批量收取与推广任务中等；
     * 行为打卡/签到/捐助/活动/评级按业务次数收紧；主页与其它默认较紧。
     */
    static int maxAttemptsFor(String category) {
        if (MemberActionBudget.CAT_GF_STEAL.equals(category)) {
            return 120;
        }
        if (MemberActionBudget.CAT_GF_COLLECT.equals(category)) {
            return 80;
        }
        if (MemberActionBudget.CAT_GF_TASK.equals(category)) {
            return 80;
        }
        if (MemberActionBudget.CAT_GF_TICK.equals(category)) {
            return 60;
        }
        if (MemberActionBudget.CAT_GF_SIGN.equals(category)) {
            return 40;
        }
        if (MemberActionBudget.CAT_GF_DONATE.equals(category)) {
            return 40;
        }
        if (MemberActionBudget.CAT_GF_CAMP.equals(category)) {
            return 40;
        }
        if (MemberActionBudget.CAT_GF_PROVE.equals(category)) {
            return 30;
        }
        if (MemberActionBudget.CAT_GF_HOME.equals(category)) {
            return 30;
        }
        return DEFAULT_MAX_ATTEMPTS_PER_KEY;
    }

    /** 登记一次响应文本：解析后按 {@link GreenFinanceResultPolicy} 分级；空响应按可重试。 */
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
     * 经营响应分级：委托 {@link GreenFinanceResultPolicy#classify(JSONObject)} 保留业务口径，
     * 再映射到共享 {@link MemberResultPolicy.Outcome} 驱动统一节拍器与循环守卫。
     */
    static MemberResultPolicy.Outcome classify(JSONObject jo) {
        if (jo == null) {
            return MemberResultPolicy.Outcome.UNKNOWN;
        }
        // ServerGuard 本地冷却回放：没有真正打到服务端，不得当成一次新的失败去累计熔断
        if (jo.optBoolean("serverGuardReplay", false)) {
            return MemberResultPolicy.Outcome.ALREADY_DONE;
        }
        return toShared(GreenFinanceResultPolicy.classify(jo));
    }

    /**
     * 保留经营的成功/幂等/上限/风控/繁忙/重试/终态/不支持语义：
     * 上限与风控/繁忙/终态同样停本轮（与经营既有 {@code shouldStopLoop} 一致），
     * 幂等已完成按成功收尾、不熔断整轮。
     */
    static MemberResultPolicy.Outcome toShared(GreenFinanceResultPolicy.Outcome outcome) {
        if (outcome == null) {
            return MemberResultPolicy.Outcome.UNKNOWN;
        }
        switch (outcome) {
            case SUCCESS:
                return MemberResultPolicy.Outcome.SUCCESS;
            case ALREADY_DONE:
                return MemberResultPolicy.Outcome.ALREADY_DONE;
            case QUOTA_LIMIT:
                return MemberResultPolicy.Outcome.QUOTA_LIMIT;
            case RISK_CONTROL:
                return MemberResultPolicy.Outcome.RISK_CONTROL;
            case SERVER_BUSY:
                return MemberResultPolicy.Outcome.SERVER_BUSY;
            case RETRYABLE:
                return MemberResultPolicy.Outcome.RETRYABLE;
            case TERMINAL:
                return MemberResultPolicy.Outcome.TERMINAL;
            case UNSUPPORTED:
                return MemberResultPolicy.Outcome.UNSUPPORTED;
            case UNKNOWN:
            default:
                return MemberResultPolicy.Outcome.UNKNOWN;
        }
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
     * 兼容原调用点的业务等待（签到/打卡/捐助/巡查间隔等）：先走统一节拍，再补足原有更大间隔；
     * 已熔断时立即返回，避免熔断后仍空等长时间。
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
