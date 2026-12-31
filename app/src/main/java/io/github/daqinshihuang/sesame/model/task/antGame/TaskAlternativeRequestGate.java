package io.github.daqinshihuang.sesame.model.task.antGame;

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
 * 游戏任务统一完成入口（{@code antGame/TaskAlternative}）统一请求闸门。
 *
 * <p>TaskAlternative 是任务模块共用的游戏中心 / 第三方跳转任务完成入口：
 * {@code queryGameComponent}、{@code submitUserAction}、{@code submitEvent}、
 * {@code queryHomePage}、{@code completeBrowseTask}、{@code batchReceiveTaskPrize}、
 * {@code queryRecommendGames}、{@code drawGameCenterAward}、{@code floatingball.consult/complete}、
 * {@code queryCallAppSchema}、组件领奖（{@code receiveLadderTaskPrize / walkgrid.receiveZlTaskPrize}）
 * 共 13 处 {@code ApplicationHook.requestString}，以及淘宝任务上报
 * （{@code notifyAlipayTaskFinish}）与淘宝人生上报（{@code taobaolife.get antFinishTask}）
 * 2 处 {@code MtopCaller.call} 全部直连；2 处固定 {@code TimeUtil.sleep(500/300)} 自己控节奏。
 * 一旦命中风控（1009）或服务端上限，组件查询与落地链接查询仍会一轮轮继续打。
 *
 * <p>本闸门把上述请求（经 {@link TaskAlternativeRpcCall} 统一入口）纳入：
 * <ul>
 *   <li>每日预算：按请求路径映射到 {@code MemberActionBudget} 的游戏任务分类
 *       （{@code taskalt.*}），落盘 {@code task_alternative_daily_budget.json}；</li>
 *   <li>节拍：最小间隔 500ms + 250ms 稳定抖动；原 500/300ms 停留由 {@link #pause(long)} 补足；</li>
 *   <li>循环守卫：单轮 500 次请求上限、同 key 尝试上限（组件/进入最宽、领奖次之、补量与查询收紧）；</li>
 *   <li>熔断：连续 3 次失败、风控（1009/操作频繁）、繁忙（102）、终态（参数非法/活动结束/未开通）、
 *       不支持 RPC（400000040）立即停本轮；</li>
 *   <li>结果分级：先识别 MTOP {@code ret}（成功 / FAIL_SYS / 业务文案），再交由共享
 *       {@link MemberResultPolicy}；单任务「已达上限 / 已领完」按已完成收尾、不熔断整轮；
 *       {@code serverGuardReplay} 本地冷却回放豁免为 {@code ALREADY_DONE}；</li>
 *   <li>轮次：TaskAlternative 不是独立 run 的任务类，每轮由各任务模块的 run 触发；以
 *       「60 秒内无请求即视为新一轮」在 {@link #beginRoundIfIdle()} 自动开轮，
 *       避免每进来一个任务就重置单轮计数与熔断状态。</li>
 * </ul>
 *
 * <p>用法：{@link TaskAlternative#handleGameTask} 入口调 {@link #beginRoundIfIdle()}；
 * RPC 前 {@link #allow(String, String)}；RPC 后 {@link #record(String)}；循环里用 {@link #isStopped()} 提前退出。
 */
public final class TaskAlternativeRequestGate {

    /** 单轮最多请求次数（覆盖一次 run 内的任务列表、游戏组件、补量与组件领奖循环）。 */
    private static final int MAX_ROUND_REQUESTS = 500;
    /** 最小请求间隔（毫秒）。 */
    private static final long MIN_INTERVAL_MS = 500L;
    /** 抖动幅度（毫秒）：稳定伪随机，避免机械固定节奏。 */
    private static final long JITTER_MS = 250L;
    /** 连续失败熔断阈值。 */
    private static final int MAX_CONSECUTIVE_FAILURES = 3;
    /** 同 key 单轮最多尝试次数（默认值；分类放宽/收紧见 {@link #maxAttemptsFor(String)}）。 */
    private static final int DEFAULT_MAX_ATTEMPTS_PER_KEY = 6;
    /** 距上一次请求超过该间隔即视为新一轮（各任务模块的 run 之间至少隔一个调度周期）。 */
    private static final long ROUND_IDLE_RESET_MS = 60_000L;

    /** 全局闸门：单进程单实例，跨轮由 {@link #beginRound()} / {@link #beginRoundIfIdle()} 重置。 */
    private static final MemberRequestGate GATE = new MemberRequestGate(
            "taskAlternative",
            new MemberActionPacer(MAX_ROUND_REQUESTS, MIN_INTERVAL_MS, JITTER_MS, MAX_CONSECUTIVE_FAILURES),
            new MemberLoopGuard(MAX_ROUND_REQUESTS, 16, DEFAULT_MAX_ATTEMPTS_PER_KEY,
                    MAX_CONSECUTIVE_FAILURES, 3),
            TaskAlternativeBudget::consume,
            // 组件查询是游戏任务唯一入口：查不到组件就无从进入游戏，后续进入/首帧全部跳过
            new java.util.HashSet<>(java.util.Collections.singletonList(
                    MemberActionBudget.CAT_TASKALT_COMPONENT)),
            null);

    /** 上一次真正发出请求的时间（毫秒）；用于自动识别新一轮。 */
    private static volatile long lastRequestAt;

    private TaskAlternativeRequestGate() {
    }

    /**
     * 入口自动开轮：距上一次请求超过 {@link #ROUND_IDLE_RESET_MS}（或首次调用）时，
     * 重置节拍与守卫并校验业务日预算；同一轮内多次 handleGameTask 调用不会重置计数。
     */
    public static void beginRoundIfIdle() {
        long now = System.currentTimeMillis();
        if (lastRequestAt > 0L && now - lastRequestAt < ROUND_IDLE_RESET_MS) {
            return;
        }
        beginRound();
    }

    /** 显式开轮：重置节拍与守卫，并校验业务日预算。 */
    public static void beginRound() {
        GATE.beginRound();
        TaskAlternativeBudget.roll();
        lastRequestAt = System.currentTimeMillis();
    }

    /** 当前是否已熔断（风控 / 繁忙 / 终态 / 不支持 / 连续失败 / 单轮预算耗尽）。 */
    public static boolean isStopped() {
        return GATE.isStopped();
    }

    /**
     * 请求前门控：未熔断 + 同 key 本轮尝试未超上限 + 对应分类每日预算未超限。
     *
     * @param key      RPC 路径 + 关键参数（appId / sceneId / sceneCode / activityId / taskId 等）
     * @param category {@code MemberActionBudget.CAT_TASKALT_*} 分类
     */
    public static boolean allow(String key, String category) {
        if (GATE.isStopped()) {
            return false;
        }
        if (!GATE.tryRequest(key, maxAttemptsFor(category))
                || (!GATE.isCore(key, category) && !GATE.consumeBudget(category))) {
            return false;
        }
        lastRequestAt = System.currentTimeMillis();
        return true;
    }

    /**
     * 同 key 单轮尝试上限：组件查询与进入（同一 appId 多档任务反复进入）最宽；
     * 组件领奖次之；补量/浮动球中等；领奖、落地链接与淘宝上报收紧；其它默认最紧。
     */
    static int maxAttemptsFor(String category) {
        if (MemberActionBudget.CAT_TASKALT_COMPONENT.equals(category)) {
            return 40;
        }
        if (MemberActionBudget.CAT_TASKALT_ENTER.equals(category)) {
            return 40;
        }
        if (MemberActionBudget.CAT_TASKALT_PRIZE.equals(category)) {
            return 30;
        }
        if (MemberActionBudget.CAT_TASKALT_BROWSE.equals(category)) {
            return 20;
        }
        if (MemberActionBudget.CAT_TASKALT_FLOATING.equals(category)) {
            return 20;
        }
        if (MemberActionBudget.CAT_TASKALT_AWARD.equals(category)) {
            return 10;
        }
        if (MemberActionBudget.CAT_TASKALT_SCHEMA.equals(category)) {
            return 10;
        }
        if (MemberActionBudget.CAT_TASKALT_TAOBAO.equals(category)) {
            return 10;
        }
        if (MemberActionBudget.CAT_TASKALT_TAOLIFE.equals(category)) {
            return 10;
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
     * 游戏任务响应分级：先识别 MTOP {@code ret}（{@code SUCCESS::} / {@code FAIL_SYS_*} /
     * {@code FAIL_BIZ_*}），其余交由共享 {@link MemberResultPolicy}。
     *
     * <p>单任务上限（已达上限 / 已领完 / 领奖上限）只停该任务，按已完成收尾，不熔断整轮——
     * 同一轮还要继续其它游戏任务与补量；风控、繁忙、终态、不支持与连续失败立即停本轮。
     */
    static MemberResultPolicy.Outcome classify(JSONObject jo) {
        if (jo == null) {
            return MemberResultPolicy.Outcome.UNKNOWN;
        }
        // ServerGuard 本地冷却回放：没有真正打到服务端，不得当成一次新的失败去累计熔断
        if (jo.optBoolean("serverGuardReplay", false)) {
            return MemberResultPolicy.Outcome.ALREADY_DONE;
        }
        MemberResultPolicy.Outcome byRet = classifyRet(jo);
        if (byRet != null) {
            // 逐任务上限只停该项，不熔断整轮（同一轮还要继续其它游戏任务与补量）
            return byRet == MemberResultPolicy.Outcome.QUOTA_LIMIT
                    ? MemberResultPolicy.Outcome.ALREADY_DONE : byRet;
        }
        MemberResultPolicy.Outcome shared = MemberResultPolicy.classify(jo);
        // 游戏任务侧的上限是逐任务/逐场景的：命中上限只停该项，不熔断整轮
        if (shared == MemberResultPolicy.Outcome.QUOTA_LIMIT) {
            return MemberResultPolicy.Outcome.ALREADY_DONE;
        }
        return shared;
    }

    /**
     * MTOP 响应 {@code ret:["SUCCESS::接口调用成功"]} 的单列分级；无 ret 数组返回 null 交共享兜底。
     */
    private static MemberResultPolicy.Outcome classifyRet(JSONObject jo) {
        JSONArray ret = jo.optJSONArray("ret");
        if (ret == null || ret.length() == 0) {
            return null;
        }
        String head = ret.optString(0, "");
        if (head.isEmpty()) {
            return null;
        }
        String upper = head.toUpperCase(Locale.ROOT);
        if (upper.startsWith("SUCCESS")) {
            return MemberResultPolicy.Outcome.SUCCESS;
        }
        int idx = head.indexOf("::");
        String msg = idx >= 0 ? head.substring(idx + 2) : head;
        MemberResultPolicy.Outcome byMsg = MemberResultPolicy.classify("", msg);
        if (byMsg != MemberResultPolicy.Outcome.UNKNOWN) {
            return byMsg;
        }
        if (upper.contains("FAIL_SYS_SESSION") || upper.contains("SESSION_EXPIRED")) {
            return MemberResultPolicy.Outcome.TERMINAL;
        }
        if (upper.contains("FAIL_SYS") || upper.contains("FAIL_BIZ")) {
            return MemberResultPolicy.Outcome.RETRYABLE;
        }
        return null;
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
     * 兼容原调用点的业务等待（进入游戏/首帧前后 500/300ms 停留）：先走统一节拍，再补足原有更大间隔；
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
