package io.github.daqinshihuang.sesame.model.task.antOrchard;

import java.util.Locale;

import org.json.JSONArray;
import org.json.JSONObject;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionPacer;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberLoopGuard;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberRequestGate;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 芭芭农场（antOrchard）统一请求闸门。
 *
 * <p>此前农场的节奏完全由调用点自己控制：{@code TimeUtil.sleep(500~8000)} 散落 40 处、
 * 施肥/任务/抽抽乐/助农刮卡/好友助力/广告权益/游戏时长各按业务计数循环，没有每日分类上限、
 * 没有单轮请求预算、没有同 key 尝试上限，也没有按结果的熔断；命中 1009 之前仍会一轮轮空撞，
 * 风控后连 {@code orchardIndex} 与任务列表一起被拦。
 *
 * <p>本闸门把整包农场 RPC（{@link AntOrchardRpcCall} 的每个方法、{@link AntOrchardGameStayTask}
 * 的游戏时长上报、{@link AntOrchardAutoHarvest} 的收获 MTOP 调用）统一纳入：
 * <ul>
 *   <li>每日预算：按接口路径映射到 {@code MemberActionBudget} 的农场分类
 *       （{@code orchard.*}），落盘 {@code orchard_daily_budget.json}；</li>
 *   <li>节拍：最小间隔 350ms + 250ms 稳定抖动；调用点原有的停留/间隔由 {@link #pause(long)} 补足；</li>
 *   <li>循环守卫：单轮 800 次请求上限、同 key 尝试上限（施肥/乐园/抽奖放宽，收成/其它收紧）；</li>
 *   <li>熔断：连续 3 次失败、风控（1009）、繁忙（102）、终态（参数非法/活动结束）立即停；</li>
 *   <li>结果分级：{@link #classify(JSONObject)} 兼容农场的 {@code success/resultCode=100/code=100000000}
 *       口径；「已领取/已领完/今日上限/已参与/未中奖/次数上限」等幂等或额度类按收尾处理
 *       （映射为 ALREADY_DONE），不熔断整轮——农场一轮里几十个任务/好友/活动各有自己的次数上限，
 *       一个上限不能带走整轮。</li>
 * </ul>
 *
 * <p>用法：每轮入口（{@link AntOrchard#run()}）调 {@link #beginRound()}；RPC 前
 * {@link #allow(String, String)}；RPC 后 {@link #record(String)}；循环里用 {@link #isStopped()} 提前退出。
 */
public final class OrchardRequestGate {

    /** 单轮最多请求次数（覆盖施肥 200、任务逐条、抽抽乐、助农刮卡、广告权益、游戏时长）。 */
    private static final int MAX_ROUND_REQUESTS = 800;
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
            "antOrchard",
            new MemberActionPacer(MAX_ROUND_REQUESTS, MIN_INTERVAL_MS, JITTER_MS, MAX_CONSECUTIVE_FAILURES),
            new MemberLoopGuard(MAX_ROUND_REQUESTS, 20, DEFAULT_MAX_ATTEMPTS_PER_KEY,
                    MAX_CONSECUTIVE_FAILURES, 3),
            OrchardBudget::consume,
            null,
            // 开园检查是芭芭农场唯一入口：被预算拦下时 run() 直接返回，整轮 0 秒结束
            new java.util.HashSet<>(java.util.Collections.singletonList("com.alipay.antfarm.orchardIndex")));

    private OrchardRequestGate() {
    }

    /** 每轮开头调用：重置节拍与守卫，并校验业务日预算。 */
    public static void beginRound() {
        GATE.beginRound();
        OrchardBudget.roll();
    }

    /** 当前是否已熔断（风控 / 上限 / 连续失败 / 单轮预算耗尽）。 */
    public static boolean isStopped() {
        return GATE.isStopped();
    }

    /**
     * 请求前门控：未熔断 + 同 key 本轮尝试未超上限 + 对应分类每日预算未超限。
     *
     * @param key      RPC 路径 + 关键参数（如 taskType / bizKey / scene / appId）
     * @param category {@code MemberActionBudget.CAT_ORCHARD_*} 分类
     */
    public static boolean allow(String key, String category) {
        return !GATE.isStopped()
                && GATE.tryRequest(key, maxAttemptsFor(category))
                && (GATE.isCore(key, category) || GATE.consumeBudget(category));
    }

    /**
     * 同 key 单轮尝试上限：施肥（同一场景最多 200 次）与乐园/抽奖（按次数循环、广告位多轮）
     * 放宽；任务/好友/活动中等；收成/主页收紧。
     */
    static int maxAttemptsFor(String category) {
        if (MemberActionBudget.CAT_ORCHARD_CARE.equals(category)) {
            return 240;
        }
        if (MemberActionBudget.CAT_ORCHARD_GAME.equals(category)) {
            return 120;
        }
        if (MemberActionBudget.CAT_ORCHARD_DRAW.equals(category)) {
            return 100;
        }
        if (MemberActionBudget.CAT_ORCHARD_AD.equals(category)) {
            return 80;
        }
        if (MemberActionBudget.CAT_ORCHARD_TASK.equals(category)) {
            return 80;
        }
        if (MemberActionBudget.CAT_ORCHARD_FRIEND.equals(category)) {
            return 60;
        }
        if (MemberActionBudget.CAT_ORCHARD_ACTIVITY.equals(category)) {
            return 60;
        }
        if (MemberActionBudget.CAT_ORCHARD_HOME.equals(category)) {
            return 40;
        }
        if (MemberActionBudget.CAT_ORCHARD_HARVEST.equals(category)) {
            return 40;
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

    /** 直接登记一次已解析响应（供子流程已持有 JSONObject 的调用点复用）。 */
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
     * 农场响应分级：风控 > 不支持 RPC > 终态 > 繁忙 > 成功 > 幂等/额度 > 可重试 > 未知。
     *
     * <p>顺序要点：
     * <ul>
     *   <li>风控最优先，即使同时带 success 也不放过（含广告位 cheating traffic）；</li>
     *   <li>成功先于幂等判定：{@code success=true} / {@code resultCode=100} / {@code code=100000000}
     *       / {@code errCode=0} / {@code orchardResultCode=SUCCESS} 都算成功；</li>
     *   <li>「已领取/已领完/今日上限」等归 ALREADY_DONE 而非 QUOTA_LIMIT：一个任务/好友的上限
     *       不应让整轮其他步骤全部停掉；</li>
     *   <li>广告位 602（当日上限）与合种 H54（已在队伍）按幂等收尾，不熔断整轮。</li>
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
                || all.contains("账号异常") || all.contains("CAPTCHA")
                || all.contains("CHEATING TRAFFIC")) {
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
        // 102 只认业务码精确值：文案里含 102 的数字会误判成繁忙，累计 3 次就熔断整轮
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
                || all.contains("库存不足") || all.contains("未中奖") || all.contains("今日次数")
                || all.contains("H54") || all.contains("602")
                // 「不在合种队伍」是账号业务状态而非接口故障：亲密度查询按多场景重试时会连续返回它，
                // 归到 UNKNOWN 会累计连续失败把整轮熔断（后续施肥等步骤被连带提前结束）
                || all.contains("NOTINTEAMPLANTERROR") || all.contains("非合种")) {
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

    /** 农场成功口径：success/isSuccess、resultCode=100|SUCCESS、code=100000000、errCode=0、orchardResultCode=SUCCESS、memo=SUCCESS。 */
    private static boolean isSuccessLike(JSONObject jo, String upperText) {
        if (jo.optBoolean("success", false) || jo.optBoolean("isSuccess", false)) {
            return true;
        }
        String resultCode = jo.optString("resultCode", "").trim();
        if ("100".equals(resultCode) || "SUCCESS".equalsIgnoreCase(resultCode)) {
            return true;
        }
        if ("SUCCESS".equalsIgnoreCase(jo.optString("orchardResultCode", "").trim())) {
            return true;
        }
        if ("100000000".equals(jo.optString("code", "").trim())) {
            return true;
        }
        if ("0".equals(jo.optString("errCode", "").trim())) {
            return true;
        }
        JSONArray ret = jo.optJSONArray("ret");
        if (ret != null && ret.length() > 0
                && ret.optString(0, "").toUpperCase(Locale.ROOT).contains("SUCCESS")) {
            return true;
        }
        return "SUCCESS".equalsIgnoreCase(jo.optString("memo", "").trim());
    }

    /** 拼接常见结果字段用于关键词分级。 */
    private static String textOf(JSONObject jo) {
        String[] fields = {"resultCode", "orchardResultCode", "errCode", "code", "errorCode", "error",
                "errorTip", "memo", "desc", "resultDesc", "errorMessage", "errorMsg", "msg", "message",
                "detail"};
        StringBuilder sb = new StringBuilder();
        for (String f : fields) {
            String v = jo.optString(f, "");
            if (v != null && !v.isEmpty()) {
                sb.append(v).append(' ');
            }
        }
        JSONArray ret = jo.optJSONArray("ret");
        if (ret != null) {
            for (int i = 0; i < ret.length(); i++) {
                String v = ret.optString(i, "");
                if (v != null && !v.isEmpty()) {
                    sb.append(v).append(' ');
                }
            }
        }
        return sb.toString();
    }

    /** 等待到下一次可请求（统一节拍）；已熔断时不等待。 */
    public static void sleep() {
        GATE.sleep();
    }

    /**
     * 兼容原调用点的业务等待（任务停留 / 抽奖间隔 / 广告播放等）：先走统一节拍，再补足原有更大间隔；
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
