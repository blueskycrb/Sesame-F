package io.github.daqinshihuang.sesame.model.task.antBookRead;

import org.json.JSONObject;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionPacer;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberLoopGuard;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberRequestGate;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 读书听书（antBookRead）统一请求闸门。
 *
 * <p>此前读书听书没有任何请求预算与熔断：主类在任务中心回读后阅读循环最多 17 次
 * {@code syncUserReadInfo} + 17 次 {@code queryReaderForestEnergyInfo}、任务按组逐条
 * {@code taskFinish}/{@code collectTaskPrize}、广告任务每任务 5 轮（每轮一次申报 + 一次领奖）、
 * 宝箱查询与开启；{@code queryTask} 遇到 FOLLOW_UP/JUMP 还会 doubleCheck 递归自己，固定
 * {@code Thread.sleep(1500)} 3 处。没有每日分类上限、没有单轮请求预算、没有同 key 尝试上限，
 * 也没有按结果的熔断；一旦命中风控（1009）或上限，整包请求继续一轮轮空撞。
 *
 * <p>本闸门把整包读书听书 RPC（{@link AntBookReadRpcCall} 全部 19 个方法）统一纳入：
 * <ul>
 *   <li>每日预算：按接口路径映射到 {@code MemberActionBudget} 的读书听书分类（{@code book.*}），
 *       落盘 {@code book_daily_budget.json}；</li>
 *   <li>节拍：最小间隔 500ms + 250ms 稳定抖动；原 1500ms 阅读/任务停留由 {@link #pause(long)} 补足；</li>
 *   <li>循环守卫：单轮 360 次请求上限、同 key 尝试上限（阅读同步最宽、任务与听书次之、宝箱收紧）；</li>
 *   <li>熔断：连续 3 次失败、风控（1009/操作频繁）、繁忙（102）、终态（未开通/参数非法/活动结束）、
 *       不支持 RPC（400000040）立即停本轮；</li>
 *   <li>结果分级：保留读书听书的业务口径（{@code success} 布尔、{@code resultCode}/{@code code}、
 *       上限与幂等「已领取/已完成/已达上限」归 {@code ALREADY_DONE} 不熔断整轮，保证同轮还能继续
 *       查任务/开宝箱），映射到共享 {@link MemberResultPolicy.Outcome} 驱动节拍器与守卫；
 *       {@code serverGuardReplay} 本地回放豁免为 {@code ALREADY_DONE}。</li>
 * </ul>
 *
 * <p>用法：每轮入口（{@link AntBookRead#run()}）调 {@link #beginRound()}；RPC 前
 * {@link #allow(String, String)}；RPC 后 {@link #record(String)}；循环里用 {@link #isStopped()} 提前退出。
 */
public final class BookReadRequestGate {

    /** 单轮最多请求次数（覆盖 17 次阅读循环、任务逐条、广告任务 5 轮、宝箱等）。 */
    private static final int MAX_ROUND_REQUESTS = 360;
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
            "antBookRead",
            new MemberActionPacer(MAX_ROUND_REQUESTS, MIN_INTERVAL_MS, JITTER_MS, MAX_CONSECUTIVE_FAILURES),
            new MemberLoopGuard(MAX_ROUND_REQUESTS, 20, DEFAULT_MAX_ATTEMPTS_PER_KEY,
                    MAX_CONSECUTIVE_FAILURES, 3),
            BookReadBudget::consume);

    private BookReadRequestGate() {
    }

    /** 每轮开头调用：重置节拍与守卫，并校验业务日预算。 */
    public static void beginRound() {
        GATE.beginRound();
        BookReadBudget.roll();
    }

    /** 当前是否已熔断（风控 / 终态 / 繁忙 / 不支持 / 连续失败 / 单轮预算耗尽）。 */
    public static boolean isStopped() {
        return GATE.isStopped();
    }

    /**
     * 请求前门控：未熔断 + 同 key 本轮尝试未超上限 + 对应分类每日预算未超限。
     *
     * @param key      RPC 路径 + 关键参数（如 bookId / chapterId / taskId / albumId / soundId）
     * @param category {@code MemberActionBudget.CAT_BOOK_*} 分类
     */
    public static boolean allow(String key, String category) {
        return !GATE.isStopped()
                && GATE.tryRequest(key, maxAttemptsFor(category))
                && GATE.consumeBudget(category);
    }

    /**
     * 同 key 单轮尝试上限：阅读同步（同一本书同一章最多 17 轮 sync + 能量回读）最宽；
     * 听书与任务中等；首页/目录/专辑/广告适中；宝箱按次数收紧；其它默认最紧。
     */
    static int maxAttemptsFor(String category) {
        if (MemberActionBudget.CAT_BOOK_READ.equals(category)) {
            return 120;
        }
        if (MemberActionBudget.CAT_BOOK_LISTEN.equals(category)) {
            return 80;
        }
        if (MemberActionBudget.CAT_BOOK_TASK.equals(category)) {
            return 80;
        }
        if (MemberActionBudget.CAT_BOOK_ENERGY.equals(category)) {
            return 60;
        }
        if (MemberActionBudget.CAT_BOOK_HOME.equals(category)) {
            return 40;
        }
        if (MemberActionBudget.CAT_BOOK_ALBUM.equals(category)) {
            return 40;
        }
        if (MemberActionBudget.CAT_BOOK_CATALOG.equals(category)) {
            return 40;
        }
        if (MemberActionBudget.CAT_BOOK_ADS.equals(category)) {
            return 40;
        }
        if (MemberActionBudget.CAT_BOOK_BOX.equals(category)) {
            return 20;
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
     * 读书听书响应分级：保留业务口径并映射到共享 {@link MemberResultPolicy.Outcome}。
     *
     * <p>上限与幂等类（今日上限/已领完/已领取/已完成等）归 {@code ALREADY_DONE}，按成功收尾且
     * 不熔断整轮——同一轮还要继续查任务列表、开宝箱，不能因为某个任务已领过就停掉整包。
     */
    static MemberResultPolicy.Outcome classify(JSONObject jo) {
        if (jo == null) {
            return MemberResultPolicy.Outcome.UNKNOWN;
        }
        // ServerGuard 本地冷却回放：没有真正打到服务端，不得当成一次新的失败去累计熔断
        if (jo.optBoolean("serverGuardReplay", false)) {
            return MemberResultPolicy.Outcome.ALREADY_DONE;
        }
        String code = firstNonEmpty(jo.optString("resultCode", ""), jo.optString("code", ""),
                jo.optString("errorCode", ""), jo.optString("error", ""));
        String desc = textOf(jo);

        // 风控最优先
        if ("1009".equals(code) || desc.contains("验证后继续") || desc.contains("人气太旺")
                || desc.contains("操作频繁") || desc.contains("操作过于频繁")
                || desc.contains("风险操作") || desc.contains("安全验证") || desc.contains("风控")) {
            return MemberResultPolicy.Outcome.RISK_CONTROL;
        }
        // 接口不支持 RPC
        if ("400000040".equals(code) || desc.contains("不支持rpc") || desc.contains("不支持RPC")
                || desc.contains("XRiverNotFound")) {
            return MemberResultPolicy.Outcome.UNSUPPORTED;
        }
        // 未开通 / 参数非法 / 已下架 / 活动结束：终态，不重试
        if ("1004".equals(code) || "INVALID_PARAM".equals(code) || "PARAM_ERROR".equals(code)
                || "UNREGISTER".equals(code) || "UNREGISTERED".equals(code)
                || "CLOSED".equals(code) || "OFFLINE".equals(code)
                || desc.contains("参数非法") || desc.contains("参数错误")
                || desc.contains("未开通") || desc.contains("未注册")
                || desc.contains("已下架") || desc.contains("活动结束") || desc.contains("活动已结束")
                || desc.contains("不存在")) {
            return MemberResultPolicy.Outcome.TERMINAL;
        }
        // 服务端繁忙
        if ("102".equals(code) || "BUSY".equals(code) || "SYSTEM_BUSY".equals(code)
                || desc.contains("服务器正在开小差") || desc.contains("系统繁忙")
                || desc.contains("服务繁忙") || desc.contains("系统拥挤")) {
            return MemberResultPolicy.Outcome.SERVER_BUSY;
        }
        // 成功：success/isSuccess 布尔、resultCode=100/SUCCESS、code=100000000/200、errCode=0、ret/memo SUCCESS
        if (isSuccessLike(jo, code, desc)) {
            return MemberResultPolicy.Outcome.SUCCESS;
        }
        // 上限与幂等已完成：按成功收尾、不熔断整轮（本轮还有其他任务/宝箱步骤）
        if ("600000027".equals(code) || "600000028".equals(code) || "600000029".equals(code)
                || "600000031".equals(code) || "QUOTA_FULL".equals(code) || "LIMIT_EXCEEDED".equals(code)
                || "NO_QUOTA".equals(code) || "ALREADY_DONE".equals(code) || "HAS_RECEIVED".equals(code)
                || desc.contains("次数上限") || desc.contains("次数已满") || desc.contains("次数用完")
                || desc.contains("次数已用完") || desc.contains("今日已满") || desc.contains("已达今日")
                || desc.contains("已达上限") || desc.contains("每日上限") || desc.contains("今日上限")
                || desc.contains("已领完") || desc.contains("已抢光") || desc.contains("已售罄")
                || desc.contains("超过上限") || desc.contains("已达最大") || desc.contains("今日已领")
                || desc.contains("已领取") || desc.contains("已领过") || desc.contains("重复领取")
                || desc.contains("已完成") || desc.contains("已打卡") || desc.contains("已签到")
                || desc.contains("已开过") || desc.contains("已开启")) {
            return MemberResultPolicy.Outcome.ALREADY_DONE;
        }
        // 可重试的瞬时失败
        if ("3000".equals(code) || "TIMEOUT".equals(code) || "NETWORK_ERROR".equals(code)
                || "500".equals(code) || "502".equals(code) || "503".equals(code) || "504".equals(code)
                || "BUSINESS_CONCURRENCE_INTERCEPT".equals(code)
                || "BUSSINESS_CONCURRENCE_INTERCEPT".equals(code)
                || desc.contains("网络") || desc.contains("超时") || desc.contains("并发")
                || desc.contains("稍后再试") || desc.contains("稍后重试")
                || desc.contains("timeout")) {
            return MemberResultPolicy.Outcome.RETRYABLE;
        }
        return MemberResultPolicy.Outcome.UNKNOWN;
    }

    private static boolean isSuccessLike(JSONObject jo, String code, String desc) {
        if (jo.optBoolean("success", false) || jo.optBoolean("isSuccess", false)) {
            return true;
        }
        if ("100".equals(code) || "SUCCESS".equalsIgnoreCase(code) || "200".equals(code)
                || "100000000".equals(code)) {
            return true;
        }
        if ("0".equals(jo.optString("errCode", ""))) {
            return true;
        }
        return desc.contains("SUCCESS") && !desc.contains("SUCCESS_FAIL");
    }

    /** 拼接回包中所有可能承载文案/错误码的字段，供分级匹配。 */
    private static String textOf(JSONObject jo) {
        StringBuilder sb = new StringBuilder();
        String[] keys = {"resultDesc", "memo", "errorMessage", "errorMsg", "errorTip", "tips", "msg",
                "message", "desc"};
        for (String k : keys) {
            String v = jo.optString(k, "");
            if (!v.isEmpty()) {
                if (sb.length() > 0) {
                    sb.append('|');
                }
                sb.append(v);
            }
        }
        return sb.toString();
    }

    private static String firstNonEmpty(String... values) {
        if (values == null) {
            return "";
        }
        for (String v : values) {
            if (v != null && !v.trim().isEmpty()) {
                return v.trim();
            }
        }
        return "";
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
     * 兼容原调用点的业务等待（阅读循环 1500ms 停留等）：先走统一节拍，再补足原有更大间隔；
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
