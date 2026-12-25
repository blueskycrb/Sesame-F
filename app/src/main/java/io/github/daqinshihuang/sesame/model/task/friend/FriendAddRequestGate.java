package io.github.daqinshihuang.sesame.model.task.friend;

import org.json.JSONObject;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionPacer;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberLoopGuard;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberRequestGate;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 自动加好友（{@code friend/FriendAddRunner}、{@code FriendRecommendRpcCall}）统一请求闸门。
 *
 * <p>自动加好友流程此前没有统一请求治理：
 * <ul>
 *   <li>发送好友申请走反射 {@code addFriendRequest}，靠 {@code dailyLimit}、{@code failLimit} 与固定间隔
 *       自控，命中 1009 / 风控文案只记一次失败、循环仍继续；</li>
 *   <li>推荐好友列表走反射 {@code getRecommendList}，失败只返回空列表；</li>
 *   <li>甜品大战排行直连 {@code ApplicationHook.requestString}；</li>
 *   <li>3 处固定 {@code TimeUtil.sleep}（失败暂停、申请间隔、通讯录搜索间隔）各自控节奏。</li>
 * </ul>
 *
 * <p>本闸门把上述请求纳入：
 * <ul>
 *   <li>每日预算：申请 / 推荐列表 / 甜品排行按 {@code MemberActionBudget} 的 {@code friend.*} 分类落盘
 *       {@code friend_add_daily_budget.json}；</li>
 *   <li>节拍：最小间隔 800ms + 200ms 稳定抖动；原 3 处固定 sleep 由 {@link #pause(long)} 补足；</li>
 *   <li>循环守卫：单轮 200 次请求上限（覆盖用户 dailyLimit 上限）、同 key 按分类限次（同一目标不重复申请）；</li>
 *   <li>熔断：连续 3 次失败、风控（1009 / 风控文案）、繁忙（102）、终态（参数非法 / 活动结束）、
 *       不支持 RPC（400000040）立即停本轮；</li>
 *   <li>结果分级：按支付宝好友 RPC 返回码分级（342/306/成功 → SUCCESS；201/人气太旺/频繁 → 对方侧限流
 *       按已完成收尾、不熔断整轮；1009/风控 → RISK_CONTROL）；{@code serverGuardReplay} 豁免为
 *       {@code ALREADY_DONE}。</li>
 * </ul>
 *
 * <p>用法：{@link FriendAddRunner#run} 入口调 {@link #beginRound()}；请求前 {@link #allow(String, String)}；
 * 响应后 {@link #recordCode(int, String)}；循环里用 {@link #isStopped()} 退出。
 */
public final class FriendAddRequestGate {

    /** 单轮最多请求次数（覆盖一次 run 内直到 dailyLimit 的逐人申请）。 */
    private static final int MAX_ROUND_REQUESTS = 200;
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
            "friendAdd",
            new MemberActionPacer(MAX_ROUND_REQUESTS, MIN_INTERVAL_MS, JITTER_MS, MAX_CONSECUTIVE_FAILURES),
            new MemberLoopGuard(MAX_ROUND_REQUESTS, 16, DEFAULT_MAX_ATTEMPTS_PER_KEY,
                    MAX_CONSECUTIVE_FAILURES, 3),
            FriendAddBudget::consume);

    private FriendAddRequestGate() {
    }

    /** 显式开轮：重置节拍与守卫，并校验业务日预算。 */
    public static void beginRound() {
        GATE.beginRound();
        FriendAddBudget.roll();
    }

    /** 当前是否已熔断（风控 / 繁忙 / 终态 / 不支持 / 连续失败 / 单轮预算耗尽）。 */
    public static boolean isStopped() {
        return GATE.isStopped();
    }

    /**
     * 请求前门控：未熔断 + 同 key 本轮尝试未超上限 + 对应分类每日预算未超限。
     *
     * @param key      RPC 路径/动作 + 目标用户（targetUserId）
     * @param category {@code MemberActionBudget.CAT_FRIEND_*} 分类
     */
    public static boolean allow(String key, String category) {
        if (GATE.isStopped()) {
            return false;
        }
        return GATE.tryRequest(key, maxAttemptsFor(category)) && GATE.consumeBudget(category);
    }

    /** 同 key 单轮尝试上限：同一目标好友只申请一次；推荐/排行次之；其它默认。 */
    static int maxAttemptsFor(String category) {
        if (MemberActionBudget.CAT_FRIEND_ADD.equals(category)) {
            return 2;
        }
        if (MemberActionBudget.CAT_FRIEND_RECOMMEND.equals(category)
                || MemberActionBudget.CAT_FRIEND_RANK.equals(category)) {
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

    /** 登记一次已解析响应。 */
    public static void record(JSONObject jo) {
        GATE.record(classify(jo));
    }

    /** 登记一次请求异常：按可重试登记，连续异常同样熔断。 */
    public static void recordFailure() {
        GATE.record(MemberResultPolicy.Outcome.RETRYABLE);
    }

    /** 按好友 RPC 返回码与文案登记（反射调用拿不到 JSONObject 时使用）。 */
    public static void recordCode(int code, String desc) {
        GATE.record(classifyCode(code, desc));
    }

    /** 返回码/文案兼容 Object 形态（反射字段可能是 Integer / Long / String）。 */
    public static void recordCode(Object codeObj, String desc) {
        int code = -1;
        if (codeObj instanceof Number) {
            code = ((Number) codeObj).intValue();
        } else if (codeObj != null) {
            try {
                code = Integer.parseInt(String.valueOf(codeObj).trim());
            } catch (Throwable ignored) {
            }
        }
        recordCode(code, desc);
    }

    /**
     * 好友 RPC 返回码分级：342 已发送 / 306 已是好友 / 0,1 成功 → SUCCESS；
     * 201 / 人气太旺 / 请求已失败 / 频繁 → 对方侧限流按已完成收尾、不熔断整轮；
     * 1009 / 风控 / 设备可能 → RISK_CONTROL；102 → SERVER_BUSY；400000040 → UNSUPPORTED。
     */
    static MemberResultPolicy.Outcome classifyCode(int code, String desc) {
        String d = desc == null ? "" : desc;
        if (code == 342 || code == 306 || code == 0 || code == 1) {
            return MemberResultPolicy.Outcome.SUCCESS;
        }
        if (code == 1009 || d.contains("风控") || d.contains("设备可能")) {
            return MemberResultPolicy.Outcome.RISK_CONTROL;
        }
        if (code == 201 || d.contains("人气太旺") || d.contains("请求已失败")
                || d.contains("稍候") || d.contains("频繁")) {
            return MemberResultPolicy.Outcome.ALREADY_DONE;
        }
        if (code == 102 || d.contains("系统繁忙") || d.contains("服务繁忙")) {
            return MemberResultPolicy.Outcome.SERVER_BUSY;
        }
        if (code == 400000040) {
            return MemberResultPolicy.Outcome.UNSUPPORTED;
        }
        if (code == 1004 || d.contains("参数") || d.contains("活动结束")) {
            return MemberResultPolicy.Outcome.TERMINAL;
        }
        return MemberResultPolicy.Outcome.RETRYABLE;
    }

    /** JSON 响应分级：委托共享策略；单点上限/已发送按已完成收尾。 */
    static MemberResultPolicy.Outcome classify(JSONObject jo) {
        if (jo == null) {
            return MemberResultPolicy.Outcome.UNKNOWN;
        }
        if (jo.optBoolean("serverGuardReplay", false)) {
            return MemberResultPolicy.Outcome.ALREADY_DONE;
        }
        int code = jo.optInt("resultCode", jo.optInt("code", -1));
        String desc = jo.optString("resultDesc", jo.optString("memo", jo.optString("desc", "")));
        if (code >= 0) {
            return classifyCode(code, desc);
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
     * 兼容原调用点的业务等待（失败暂停 / 申请间隔 / 通讯录搜索间隔）：先走统一节拍，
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
