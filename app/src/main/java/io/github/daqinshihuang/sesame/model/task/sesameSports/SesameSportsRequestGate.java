package io.github.daqinshihuang.sesame.model.task.sesameSports;

import java.util.Locale;

import io.github.daqinshihuang.sesame.hook.MtopSender;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionPacer;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberLoopGuard;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberRequestGate;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 体育乐游记（sesameSports）统一请求闸门。
 *
 * <p>此前乐游记的节奏完全由调用点自己控制：前进之间 {@code randomDelay()}、任务开始/跳页/返回
 * 固定 {@code TimeUtil.sleep(700~15000)}，循环（前进 200 次、逐条任务、逐条记录、开蚌/挖矿）
 * 没有任何单轮预算、同 key 上限或结果熔断。MTOP 通道（{@code MtopSender.send}）已带签名/会话，
 * 但被限流时 {@code forward/index} 会一起被拒，且重试仍按原频次空撞。
 *
 * <p>本闸门把整包乐游记 RPC（{@link SesameSportsRpcCall} 的所有 {@code MtopSender.send}）统一纳入：
 * <ul>
 *   <li>每日预算：按接口族映射到 {@code MemberActionBudget} 的乐游记分类（{@code sesame.*}），
 *       落盘 {@code sesamesports_daily_budget.json}；</li>
 *   <li>节拍：最小间隔 350ms + 250ms 稳定抖动；调用点原有的停留/间隔由 {@link #pause(long)} 补足；</li>
 *   <li>循环守卫：单轮 520 次请求上限（前进默认 200 次 + 校准/任务/记录余量）、同 key 尝试上限；</li>
 *   <li>熔断：连续 3 次失败、风控（1009）、终态（参数非法/安全校验失败）、繁忙（102）时立即停；</li>
 *   <li>结果分级：{@link #classify} 把 MTOP Result 归到通用结果分级；「该城市今日上限」与
 *       「体力不足」按幂等收尾处理，不熔断整轮（还要切下一个城市 / 恢复原城市）。</li>
 * </ul>
 *
 * <p>用法：每轮入口（{@link SesameSports#run()}）调 {@link #beginRound()}；RPC 前
 * {@link #allow(String, String)}；RPC 后 {@link #record(MtopSender.Result)}；循环里用
 * {@link #isStopped()} 提前退出。
 */
public final class SesameSportsRequestGate {

    /** 单轮最多请求次数（覆盖默认 200 次前进、每 5 次校准、任务中心逐条上报与记录切换）。 */
    private static final int MAX_ROUND_REQUESTS = 520;
    /** 最小请求间隔（毫秒）。 */
    private static final long MIN_INTERVAL_MS = 350L;
    /** 抖动幅度（毫秒）：稳定伪随机，避免机械固定节奏。 */
    private static final long JITTER_MS = 250L;
    /** 连续失败熔断阈值。 */
    private static final int MAX_CONSECUTIVE_FAILURES = 3;
    /** 同 key 单轮最多尝试次数（默认值；分类放宽/收紧见 {@link #maxAttemptsFor(String)}）。 */
    private static final int DEFAULT_MAX_ATTEMPTS_PER_KEY = 6;

    /** 全局闸门：单进程单实例，跨轮由 {@link #beginRound()} 重置。 */
    private static final MemberRequestGate GATE = new MemberRequestGate(
            "sesameSports",
            new MemberActionPacer(MAX_ROUND_REQUESTS, MIN_INTERVAL_MS, JITTER_MS, MAX_CONSECUTIVE_FAILURES),
            new MemberLoopGuard(MAX_ROUND_REQUESTS, 20, DEFAULT_MAX_ATTEMPTS_PER_KEY,
                    MAX_CONSECUTIVE_FAILURES, 3),
            SesameSportsBudget::consume);

    private SesameSportsRequestGate() {
    }

    /** 每轮开头调用：重置节拍与守卫，并校验业务日预算。 */
    public static void beginRound() {
        GATE.beginRound();
        SesameSportsBudget.roll();
    }

    /** 当前是否已熔断（风控 / 上限 / 连续失败 / 单轮预算耗尽）。 */
    public static boolean isStopped() {
        return GATE.isStopped();
    }

    /**
     * 请求前门控：未熔断 + 同 key 本轮尝试未超上限 + 对应分类每日预算未超限。
     *
     * @param key      RPC 方法 + 关键参数（如 playingKey / taskId / playingRecordId / activityId）
     * @param category {@code MemberActionBudget.CAT_DOGSPORT_*} 分类
     */
    public static boolean allow(String key, String category) {
        return !GATE.isStopped()
                && GATE.tryRequest(key, maxAttemptsFor(category))
                && GATE.consumeBudget(category);
    }

    /**
     * 同 key 单轮尝试上限：前进按用户配置（默认 200、硬顶 2000 的场景放宽到 260）与首页校准放宽，
     * 任务中心逐条上报/回查放宽，记录切换与开蚌/挖矿/签收紧。
     */
    static int maxAttemptsFor(String category) {
        if (MemberActionBudget.CAT_DOGSPORT_FORWARD.equals(category)) {
            return 260;
        }
        if (MemberActionBudget.CAT_DOGSPORT_TASK.equals(category)) {
            return 120;
        }
        if (MemberActionBudget.CAT_DOGSPORT_HOME.equals(category)) {
            return 80;
        }
        if (MemberActionBudget.CAT_DOGSPORT_RECORD.equals(category)) {
            return 30;
        }
        if (MemberActionBudget.CAT_DOGSPORT_SIGN.equals(category)) {
            return 8;
        }
        if (MemberActionBudget.CAT_DOGSPORT_CLAM.equals(category)) {
            return 8;
        }
        if (MemberActionBudget.CAT_DOGSPORT_MINING.equals(category)) {
            return 8;
        }
        if (MemberActionBudget.CAT_DOGSPORT_SCRATCH.equals(category)) {
            return 4;
        }
        return DEFAULT_MAX_ATTEMPTS_PER_KEY;
    }

    /** 登记一次 MTOP 结果：按 {@link #classify(MtopSender.Result)} 分级后驱动熔断。 */
    public static void record(MtopSender.Result r) {
        GATE.record(classify(r));
    }

    /** 直接按通用结果分级登记（供单测/已分级调用点复用）。 */
    public static void record(MemberResultPolicy.Outcome outcome) {
        GATE.record(outcome);
    }

    /** 登记一次请求异常（网络 / 超时 / 解析失败等）：按可重试登记，连续异常同样熔断。 */
    public static void recordFailure() {
        GATE.record(MemberResultPolicy.Outcome.RETRYABLE);
    }

    /** 把 MTOP Result 分级为通用结果；null 按可重试。 */
    static MemberResultPolicy.Outcome classify(MtopSender.Result r) {
        if (r == null) {
            return MemberResultPolicy.Outcome.RETRYABLE;
        }
        if (r.ok) {
            return MemberResultPolicy.Outcome.SUCCESS;
        }
        // 单条游玩记录今日已达上限 / 当前体力不足：业务收尾信号，不熔断整轮（后续还要切城市/恢复原城市）
        if (r.isDailyLimit() || r.isPointsNotEnough()) {
            return MemberResultPolicy.Outcome.ALREADY_DONE;
        }
        if (r.isAuthExpired()) {
            return MemberResultPolicy.Outcome.RETRYABLE;
        }
        if (r.isSecurityFail()) {
            // 签名/安全校验失败（withToken 已作废 token 重试过一次仍失败）：停本轮，避免空撞
            return MemberResultPolicy.Outcome.TERMINAL;
        }
        return classify(r.retCode, r.retMsg, r.retText, r.failReason);
    }

    /**
     * 纯文本分级（便于单测）：风控 > 终态 > 繁忙 > 幂等 > 可重试。
     *
     * <p>注意 {@code NOT_SUPPORT_CURRENT_REQUEST} 不归终态：{@code doneTask} 先用 messi 前缀、
     * 失败后回退 activity 前缀，这是预期的两段尝试，不能因第一次不支持就熔断。
     */
    static MemberResultPolicy.Outcome classify(String retCode, String retMsg, String retText,
                                               String failReason) {
        String code = join(retCode, retMsg);
        String text = join(retText, failReason);
        String all = (code + " " + text).toUpperCase(Locale.ROOT);

        if (all.contains("1009") || all.contains("风控") || all.contains("人气太旺")
                || all.contains("操作频繁") || all.contains("操作过于频繁")
                || all.contains("验证后继续") || all.contains("安全验证")
                || all.contains("RISK") || all.contains("CAPTCHA")) {
            return MemberResultPolicy.Outcome.RISK_CONTROL;
        }
        if (all.contains("400000040") || all.contains("NOT_SUPPORT_RPC")
                || all.contains("不支持RPC") || all.contains("不支持rpc")) {
            return MemberResultPolicy.Outcome.UNSUPPORTED;
        }
        if (all.contains("1004") || all.contains("INVALID_PARAM") || all.contains("PARAM_ERROR")
                || all.contains("参数非法") || all.contains("参数错误")
                || all.contains("活动已结束") || all.contains("活动结束")
                || all.contains("不存在") || all.contains("UNREGISTER")
                || all.contains("ILLEGAL_ACCESS") || all.contains("SESSION_EXPIRED")
                || all.contains("NOT_LOGIN") || all.contains("AUTH_FAILED")
                || all.contains("UNAUTHORIZED")) {
            return MemberResultPolicy.Outcome.TERMINAL;
        }
        if (isCode(retCode, "102") || all.contains("SYSTEM_BUSY") || all.contains("BUSY")
                || all.contains("系统繁忙") || all.contains("服务繁忙")
                || all.contains("开小差") || all.contains("系统拥挤")) {
            return MemberResultPolicy.Outcome.SERVER_BUSY;
        }
        if (all.contains("SIGNED") || all.contains("DAILY_LIMIT") || all.contains("NOT_ENOUGH")
                || all.contains("INSUFFICIENT") || all.contains("积分不足") || all.contains("余额不足")
                || all.contains("已签") || all.contains("已领取") || all.contains("已领完")
                || all.contains("已领取过") || all.contains("重复领取") || all.contains("已完成")
                || all.contains("DUPLICATE") || all.contains("HAS_RECEIVED")) {
            return MemberResultPolicy.Outcome.ALREADY_DONE;
        }
        if (code.contains("SUCCESS") || code.equals("200") || code.equals("100")
                || code.contains("100000000")) {
            return MemberResultPolicy.Outcome.SUCCESS;
        }
        if (all.contains("TIMEOUT") || all.contains("NETWORK") || all.contains("SYSTEM_ERROR")
                || all.contains("SERVICE_UNAVAILABLE")
                || isCode(retCode, "3000", "500", "502", "503", "504")
                || all.contains("网络") || all.contains("超时")
                || all.contains("系统异常") || all.contains("系统出错") || all.contains("并发")
                || all.contains("稍后再试") || all.contains("稍后重试") || all.contains("请稍后")) {
            return MemberResultPolicy.Outcome.RETRYABLE;
        }
        return MemberResultPolicy.Outcome.UNKNOWN;
    }

    /** 业务码精确匹配：retMsg 文案里含 102/500/3000 的数字（金额、任务 id）不得当成繁忙或可重试。 */
    private static boolean isCode(String retCode, String... codes) {
        if (retCode == null || codes == null) {
            return false;
        }
        String c = retCode.trim();
        if (c.isEmpty()) {
            return false;
        }
        for (String x : codes) {
            if (x != null && x.equals(c)) {
                return true;
            }
        }
        return false;
    }

    private static String join(String a, String b) {
        String x = a == null ? "" : a.trim();
        String y = b == null ? "" : b.trim();
        return x.isEmpty() ? y : (y.isEmpty() ? x : x + " " + y);
    }

    /** 等待到下一次可请求（统一节拍）；已熔断时不等待。 */
    public static void sleep() {
        GATE.sleep();
    }

    /**
     * 兼容原调用点的业务等待（任务停留 / 切换间隔 / 前进间隔）：先走统一节拍，再补足原有更大间隔；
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
