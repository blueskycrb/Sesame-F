package io.github.daqinshihuang.sesame.model.task.antFarm;

import java.util.Locale;

import org.json.JSONObject;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionPacer;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberLoopGuard;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberRequestGate;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 蚂蚁庄园（antFarm）统一请求闸门。
 *
 * <p>此前庄园的节奏完全由调用点自己控制：{@code TimeUtil.sleep(300~15100)} 散落 38 处、
 * 喂鸡/帮喂/拜访/收蛋/任务/家庭/抽抽乐/乐园开箱/小鸡大厨的循环只靠业务标记兜底，没有每日分类上限、
 * 没有单轮请求预算、没有同 key 尝试上限，也没有按结果的熔断；命中 1009 之前仍会一轮轮空撞，
 * 风控后连 {@code enterFarm} / 任务列表查询都一起被拦。
 *
 * <p>本闸门把整包庄园 RPC（{@link AntFarmRpcCall} 的每个方法，以及 kitchen/diary 的转发入口）统一纳入：
 * <ul>
 *   <li>每日预算：按接口路径 + 参数场景码映射到 {@code MemberActionBudget} 的庄园分类
 *       （{@code farm.*}），落盘 {@code farm_daily_budget.json}；</li>
 *   <li>节拍：最小间隔 350ms + 250ms 稳定抖动；调用点原有的停留/间隔由 {@link #pause(long)} 补足；</li>
 *   <li>循环守卫：单轮 600 次请求上限、同 key 尝试上限（乐园/投喂/好友放宽，收成/其它收紧）；</li>
 *   <li>熔断：连续 3 次失败、风控（1009）、繁忙（102）、终态（参数非法/活动结束）立即停；</li>
 *   <li>结果分级：{@link #classify(JSONObject)} 兼容庄园的 {@code memo=SUCCESS} 口径；
 *       「已领取/已领完/今日上限/已参与」等幂等或额度类按收尾处理（映射为 ALREADY_DONE），
 *       不熔断整轮——庄园一轮里几十个任务/好友各有自己的次数上限，一个上限不能带走整轮。</li>
 * </ul>
 *
 * <p>用法：每轮入口（{@link AntFarm#run()}）调 {@link #beginRound()}；RPC 前
 * {@link #allow(String, String)}；RPC 后 {@link #record(String)}；循环里用 {@link #isStopped()} 提前退出。
 */
public final class FarmRequestGate {

    /** 单轮最多请求次数（覆盖进园/任务逐条申报与领奖/喂鸡/帮喂/家庭/抽抽乐/乐园/厨房）。 */
    private static final int MAX_ROUND_REQUESTS = 600;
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
            "antFarm",
            new MemberActionPacer(MAX_ROUND_REQUESTS, MIN_INTERVAL_MS, JITTER_MS, MAX_CONSECUTIVE_FAILURES),
            new MemberLoopGuard(MAX_ROUND_REQUESTS, 20, DEFAULT_MAX_ATTEMPTS_PER_KEY,
                    MAX_CONSECUTIVE_FAILURES, 3),
            FarmBudget::consume,
            null,
            // 进园是庄园唯一入口：被预算拦下时 run() 直接返回，整轮 0 秒结束、当天不再进园
            new java.util.HashSet<>(java.util.Collections.singletonList("com.alipay.antfarm.enterFarm")));

    private FarmRequestGate() {
    }

    /** 每轮开头调用：重置节拍与守卫，并校验业务日预算。 */
    public static void beginRound() {
        GATE.beginRound();
        FarmBudget.roll();
    }

    /** 当前是否已熔断（风控 / 上限 / 连续失败 / 单轮预算耗尽）。 */
    public static boolean isStopped() {
        return GATE.isStopped();
    }

    /**
     * 请求前门控：未熔断 + 同 key 本轮尝试未超上限 + 对应分类每日预算未超限。
     *
     * @param key      RPC 路径 + 关键参数（如 bizKey / taskId / friendFarmId / projectId）
     * @param category {@code MemberActionBudget.CAT_FARM_*} 分类
     */
    public static boolean allow(String key, String category) {
        return !GATE.isStopped()
                && GATE.tryRequest(key, maxAttemptsFor(category))
                && (GATE.isCore(key, category) || GATE.consumeBudget(category));
    }

    /**
     * 同 key 单轮尝试上限：乐园（开箱/抽抽乐/商店翻页）与投喂/好友（同一 key 会被多轮循环复用）
     * 放宽；任务（逐条申报 + 列表复核）中等；收成/其它收紧。
     */
    static int maxAttemptsFor(String category) {
        if (MemberActionBudget.CAT_FARM_GAME.equals(category)) {
            return 100;
        }
        if (MemberActionBudget.CAT_FARM_FEED.equals(category)) {
            return 80;
        }
        if (MemberActionBudget.CAT_FARM_FRIEND.equals(category)) {
            return 60;
        }
        if (MemberActionBudget.CAT_FARM_TASK.equals(category)) {
            return 60;
        }
        if (MemberActionBudget.CAT_FARM_KITCHEN.equals(category)) {
            return 60;
        }
        if (MemberActionBudget.CAT_FARM_CHICKEN.equals(category)) {
            return 40;
        }
        if (MemberActionBudget.CAT_FARM_HOME.equals(category)) {
            return 30;
        }
        if (MemberActionBudget.CAT_FARM_DONATE.equals(category)) {
            return 30;
        }
        if (MemberActionBudget.CAT_FARM_HARVEST.equals(category)) {
            return 20;
        }
        return DEFAULT_MAX_ATTEMPTS_PER_KEY;
    }

    /** 登记一次响应文本：解析后按 {@link #classify(JSONObject)} 分级；空响应按可重试。 */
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

    /** 直接登记一次已解析响应（供厨房/日报等已持有 JSONObject 的调用点复用）。 */
    public static void record(JSONObject jo) {
        GATE.record(classify(jo));
    }

    /** 直接按通用结果分级登记。 */
    public static void record(MemberResultPolicy.Outcome outcome) {
        GATE.record(outcome);
    }

    /** 登记一次请求异常（网络 / 超时 / 解析失败等）：按可重试登记，连续异常同样熔断。 */
    public static void recordFailure() {
        GATE.record(MemberResultPolicy.Outcome.RETRYABLE);
    }

    /**
     * 庄园响应分级：风控 > 不支持 RPC > 终态 > 繁忙 > 成功 > 幂等/额度 > 可重试 > 未知。
     *
     * <p>顺序要点：
     * <ul>
     *   <li>风控最优先，即使同时带 success 也不放过；</li>
     *   <li>成功先于幂等判定：{@code memo=SUCCESS} 是庄园的通用成功口径（{@code MessageUtil.checkMemo}）；</li>
     *   <li>「已领取/已领完/今日上限」等归 ALREADY_DONE 而非 QUOTA_LIMIT：一个任务/好友的上限
     *       不应让整轮其他步骤全部停掉。</li>
     * </ul>
     */
    static MemberResultPolicy.Outcome classify(JSONObject jo) {
        if (jo == null) {
            return MemberResultPolicy.Outcome.UNKNOWN;
        }
        // ServerGuard 本地冷却回放：没有真正打到服务端，不得当成一次新的失败去累计熔断
        if (jo.optBoolean("serverGuardReplay", false)) {
            return MemberResultPolicy.Outcome.ALREADY_DONE;
        }
        String all = textOf(jo).toUpperCase(Locale.ROOT);
        if (all.contains("1009") || all.contains("风控") || all.contains("人气太旺")
                || all.contains("验证后继续") || all.contains("安全验证") || all.contains("风险操作")
                || all.contains("操作频繁") || all.contains("操作过于频繁")
                || all.contains("账号异常") || all.contains("CAPTCHA")) {
            return MemberResultPolicy.Outcome.RISK_CONTROL;
        }
        if (all.contains("400000040") || all.contains("不支持RPC") || all.contains("不支持rpc")
                || all.contains("XRIVERNOTFOUND") || all.contains("RPC调用")) {
            return MemberResultPolicy.Outcome.UNSUPPORTED;
        }
        if (all.contains("1004") || all.contains("INVALID_PARAM") || all.contains("PARAM_ERROR")
                || all.contains("参数非法") || all.contains("参数错误")
                || all.contains("活动已结束") || all.contains("活动结束")
                || all.contains("未开通") || all.contains("未注册") || all.contains("已下架")
                || all.contains("已失效") || all.contains("ILLEGAL_ACCESS")
                || all.contains("SESSION_EXPIRED") || all.contains("NOT_LOGIN")
                || all.contains("AUTH_FAILED") || all.contains("UNAUTHORIZED")) {
            return MemberResultPolicy.Outcome.TERMINAL;
        }
        // 102 只认业务码字段的精确值：拼起来的文案里任何含 102 的数字（金额/任务 id）都会误判成繁忙，
        // 再累计 3 次就熔断整轮。
        if (MemberResultPolicy.codeEquals(jo, "102") || all.contains("SYSTEM_BUSY") || all.contains("服务器正在开小差")
                || all.contains("服务器开小差") || all.contains("系统繁忙") || all.contains("服务繁忙")
                || all.contains("系统拥挤") || all.contains("开小差")) {
            return MemberResultPolicy.Outcome.SERVER_BUSY;
        }
        if (isSuccessLike(jo, all)) {
            return MemberResultPolicy.Outcome.SUCCESS;
        }
        if (all.contains("ALREADY") || all.contains("DUPLICATE") || all.contains("HAS_RECEIVED")
                || all.contains("RECEIVED") || all.contains("已领取") || all.contains("已领完")
                || all.contains("已领过") || all.contains("已经领取") || all.contains("重复领取")
                || all.contains("无法重复") || all.contains("已完成") || all.contains("已签到")
                || all.contains("已签过") || all.contains("已参与") || all.contains("已兑换")
                || all.contains("已售罄") || all.contains("已抢光") || all.contains("已抢完")
                || all.contains("今日上限") || all.contains("今日已") || all.contains("已达上限")
                || all.contains("次数上限") || all.contains("次数已用完") || all.contains("次数不足")
                || all.contains("每日上限") || all.contains("领取上限") || all.contains("超过上限")
                || all.contains("库存不足") || all.contains("未中奖") || all.contains("今日次数")) {
            return MemberResultPolicy.Outcome.ALREADY_DONE;
        }
        if (all.contains("TIMEOUT") || all.contains("NETWORK") || all.contains("SYSTEM_ERROR")
                || MemberResultPolicy.codeEquals(jo, "3000", "500", "502", "503", "504") || all.contains("网络")
                || all.contains("超时") || all.contains("系统异常") || all.contains("系统出错")
                || all.contains("并发") || all.contains("稍后再试") || all.contains("稍后重试")
                || all.contains("请稍后")) {
            return MemberResultPolicy.Outcome.RETRYABLE;
        }
        return MemberResultPolicy.Outcome.UNKNOWN;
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

    /** 庄园成功口径：memo=SUCCESS / success=true / isSuccess=true / resultCode=100|SUCCESS / code=100000000。 */
    private static boolean isSuccessLike(JSONObject jo, String upperText) {
        if ("SUCCESS".equalsIgnoreCase(jo.optString("memo", "").trim())) {
            return true;
        }
        if (jo.optBoolean("success", false) || jo.optBoolean("isSuccess", false)) {
            return true;
        }
        String resultCode = jo.optString("resultCode", "").trim();
        if ("100".equals(resultCode) || "SUCCESS".equalsIgnoreCase(resultCode)) {
            return true;
        }
        if ("100000000".equals(jo.optString("code", "").trim())) {
            return true;
        }
        return false;
    }

    /** 拼接常见结果字段用于关键词分级。 */
    private static String textOf(JSONObject jo) {
        String[] fields = {"resultCode", "code", "errorCode", "error", "errorTip", "memo",
                "desc", "resultDesc", "errorMessage", "msg", "message", "errorMsg", "detail"};
        StringBuilder sb = new StringBuilder();
        for (String f : fields) {
            String v = jo.optString(f, "");
            if (v != null && !v.isEmpty()) {
                sb.append(v).append(' ');
            }
        }
        return sb.toString();
    }

    /** 等待到下一次可请求（统一节拍）；已熔断时不等待。 */
    public static void sleep() {
        GATE.sleep();
    }

    /**
     * 兼容原调用点的业务等待（任务停留 / 收蛋 / 抽抽乐间隔等）：先走统一节拍，再补足原有更大间隔；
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
