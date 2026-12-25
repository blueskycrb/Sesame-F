package io.github.daqinshihuang.sesame.model.task.plantingFlowers;

import org.json.JSONObject;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionPacer;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberLoopGuard;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberRequestGate;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 种花大作战（{@code plantingFlowers/PlantingFlowers}）统一请求闸门。
 *
 * <p>种花大作战是第三方小程序，所有请求经 {@code PlantingFlowersRpcCall.requestRaw}
 * 直连 HTTP（{@code HttpURLConnection}，不走 {@code ApplicationHook.requestString}）：
 * <ul>
 *   <li>登录会话、任务/活动/配置查询、签到、领奖、浇水、助力、抽奖、口令池等 20+ 个接口；</li>
 *   <li>此前只有「立即停止任何形式的非法访问」当日停止标记（{@code FLAG_ILLEGAL_ACCESS}）与
 *       8 处固定 {@code TimeUtil.sleep}，没有统一每日预算、节拍、同 key 上限与连续失败熔断；</li>
 *   <li>网络异常、空响应只返回 null，调用方继续推进后续步骤。</li>
 * </ul>
 *
 * <p>本闸门把上述请求纳入：
 * <ul>
 *   <li>每日预算：按 URL/方法映射到 {@code MemberActionBudget} 的 {@code planting.*} 分类，
 *       落盘 {@code planting_flowers_daily_budget.json}；</li>
 *   <li>节拍：最小间隔 800ms + 200ms 稳定抖动；原 8 处固定 sleep 由 {@link #pause(long)} 补足；</li>
 *   <li>循环守卫：单轮 120 次请求上限、同 key（方法 + 路径 + 请求体）按分类限次；</li>
 *   <li>熔断：连续 3 次失败、风控（非法访问提示 / 1009 / 操作频繁）、繁忙（102）、
 *       终态（token 失效 / 参数非法 / 活动结束）立即停本轮；</li>
 *   <li>结果分级：种花接口成功码为 {@code code==200} 或 {@code data.code==200}；次数上限/已领取
 *       按已完成收尾、不熔断整轮；{@code serverGuardReplay} 豁免为 {@code ALREADY_DONE}；
 *       其余委托共享 {@link MemberResultPolicy}。</li>
 * </ul>
 *
 * <p>用法：{@link PlantingFlowers#run()} 入口调 {@link #beginRound()}；{@code requestRaw} 前
 * {@link #allow(String, String)}；响应后 {@link #record(String)}；循环里用 {@link #isStopped()} 退出。
 */
public final class PlantingFlowersRequestGate {

    /** 单轮最多请求次数（覆盖一次 run 内登录 + 全部子任务 + 口令池）。 */
    private static final int MAX_ROUND_REQUESTS = 120;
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
            "plantingFlowers",
            new MemberActionPacer(MAX_ROUND_REQUESTS, MIN_INTERVAL_MS, JITTER_MS, MAX_CONSECUTIVE_FAILURES),
            new MemberLoopGuard(MAX_ROUND_REQUESTS, 16, DEFAULT_MAX_ATTEMPTS_PER_KEY,
                    MAX_CONSECUTIVE_FAILURES, 3),
            PlantingFlowersBudget::consume);

    private PlantingFlowersRequestGate() {
    }

    /** 显式开轮：重置节拍与守卫，并校验业务日预算。 */
    public static void beginRound() {
        GATE.beginRound();
        PlantingFlowersBudget.roll();
    }

    /** 当前是否已熔断（风控 / 繁忙 / 终态 / 不支持 / 连续失败 / 单轮预算耗尽）。 */
    public static boolean isStopped() {
        return GATE.isStopped();
    }

    /**
     * 请求前门控：未熔断 + 同 key 本轮尝试未超上限 + 对应分类每日预算未超限。
     *
     * @param key      方法 + 路径 + 请求体（种植花接口）
     * @param category {@code MemberActionBudget.CAT_PLANTING_*} 分类
     */
    public static boolean allow(String key, String category) {
        if (GATE.isStopped()) {
            return false;
        }
        return GATE.tryRequest(key, maxAttemptsFor(category)) && GATE.consumeBudget(category);
    }

    /** 同 key 单轮尝试上限：登录 2、查询 4、动作 4、其它 3。 */
    static int maxAttemptsFor(String category) {
        if (MemberActionBudget.CAT_PLANTING_AUTH.equals(category)) {
            return 2;
        }
        if (MemberActionBudget.CAT_PLANTING_QUERY.equals(category)) {
            return 4;
        }
        if (MemberActionBudget.CAT_PLANTING_ACTION.equals(category)) {
            return 4;
        }
        return DEFAULT_MAX_ATTEMPTS_PER_KEY;
    }

    /** 登记一次响应文本：非法访问提示按风控；空响应按可重试。 */
    public static void record(String raw) {
        GATE.record(classify(raw));
    }

    /** 直接登记一次已解析响应。 */
    public static void record(JSONObject jo) {
        GATE.record(classify(jo));
    }

    /** 直接按共享结果分级登记。 */
    public static void record(MemberResultPolicy.Outcome outcome) {
        GATE.record(outcome);
    }

    /** 登记一次请求异常（网络 / 超时等）：按可重试登记，连续异常同样熔断。 */
    public static void recordFailure() {
        GATE.record(MemberResultPolicy.Outcome.RETRYABLE);
    }

    /** JSON 响应分级：200 成功；非法访问/风控→RISK_CONTROL；次数上限降级；其余委托共享策略。 */
    static MemberResultPolicy.Outcome classify(JSONObject jo) {
        if (jo == null) {
            return MemberResultPolicy.Outcome.UNKNOWN;
        }
        if (jo.optBoolean("serverGuardReplay", false)) {
            return MemberResultPolicy.Outcome.ALREADY_DONE;
        }
        int code = jo.optInt("code", -1);
        JSONObject data = jo.optJSONObject("data");
        int dataCode = data != null ? data.optInt("code", -1) : -1;
        String msg = jo.optString("message", data != null ? data.optString("message", "") : "");
        if (code == 200 || dataCode == 200) {
            return MemberResultPolicy.Outcome.SUCCESS;
        }
        if (msg.contains("非法访问") || msg.contains("风控") || msg.contains("频繁")) {
            return MemberResultPolicy.Outcome.RISK_CONTROL;
        }
        if (msg.contains("token") || msg.contains("Token") || msg.contains("登录")
                || msg.contains("失效") || msg.contains("过期")) {
            return MemberResultPolicy.Outcome.TERMINAL;
        }
        if (msg.contains("已达上限") || msg.contains("次数上限") || msg.contains("已领取")
                || msg.contains("已签到") || msg.contains("已完成") || msg.contains("已经")) {
            return MemberResultPolicy.Outcome.ALREADY_DONE;
        }
        if (msg.contains("繁忙") || msg.contains("开小差")) {
            return MemberResultPolicy.Outcome.SERVER_BUSY;
        }
        if (msg.contains("活动结束") || msg.contains("参数") || msg.contains("未开通")) {
            return MemberResultPolicy.Outcome.TERMINAL;
        }
        MemberResultPolicy.Outcome shared = MemberResultPolicy.classify(jo);
        if (shared == MemberResultPolicy.Outcome.QUOTA_LIMIT) {
            return MemberResultPolicy.Outcome.ALREADY_DONE;
        }
        if (shared == MemberResultPolicy.Outcome.UNKNOWN) {
            // 第三方接口响应形态不一（如口令池列表），HTTP 已正常返回即不按失败累计
            return MemberResultPolicy.Outcome.SUCCESS;
        }
        return shared;
    }

    /** 文本形态分级（便于单测）；非法访问提示直接按风控。 */
    static MemberResultPolicy.Outcome classify(String raw) {
        if (raw == null) {
            return MemberResultPolicy.Outcome.UNKNOWN;
        }
        if (raw.trim().isEmpty()) {
            return MemberResultPolicy.Outcome.RETRYABLE;
        }
        if (raw.contains("立即停止任何形式的非法访问")) {
            return MemberResultPolicy.Outcome.RISK_CONTROL;
        }
        try {
            return classify(new JSONObject(raw));
        } catch (Throwable t) {
            // 非 JSON（口令池等纯文本响应）按成功收尾，不累计失败
            return MemberResultPolicy.Outcome.SUCCESS;
        }
    }

    /** 等待到下一次可请求（统一节拍）；已熔断时不等待。 */
    public static void sleep() {
        GATE.sleep();
    }

    /**
     * 兼容原调用点的业务等待（浏览/上报/切换间隔）：先走统一节拍，再补足更大的间隔；已熔断时立即返回。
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
