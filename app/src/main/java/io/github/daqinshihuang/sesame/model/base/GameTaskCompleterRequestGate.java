package io.github.daqinshihuang.sesame.model.base;

import org.json.JSONArray;
import org.json.JSONObject;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionPacer;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberLoopGuard;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberRequestGate;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 游戏任务补做（{@code GameTaskCompleter}）统一请求闸门。
 *
 * <p>黑名单任务补做此前在 {@code GameTaskCompleter.request} 直连
 * {@code ApplicationHook.requestString}：每次补做一个任务连续打
 * {@code queryGameComponent} / {@code submitUserAction} / {@code submitEvent} /
 * {@code submitUserPlayDurationAction}（或第三方 {@code mtop.aplatform.taobaolife.get}），
 * 无每日预算、无统一节拍、无同 key 限次、无连续失败熔断——单日黑名单任务多时会成片重试。
 *
 * <p>本闸门经 {@link GameTaskCompleterRpcCall} 收口：
 * <ul>
 *   <li>每日预算：按 {@code MemberActionBudget} 的 {@code gamecomplete.*} 分类落盘
 *       {@code game_task_completer_daily_budget.json}；</li>
 *   <li>节拍：最小间隔 800ms + 200ms 稳定抖动；</li>
 *   <li>循环守卫：单轮 120 次请求上限、同 key 按分类限次（查询 4、动作 3、跳转 3）；</li>
 *   <li>熔断：连续 3 次失败、风控（1009 / 验证后继续 / 操作频繁）、终态（参数非法 / 活动结束）、
 *       不支持 RPC（400000040）立即停本轮；</li>
 *   <li>结果分级：委托共享 {@link MemberResultPolicy}；{@code success:true} 判成功，
 *       {@code serverGuardReplay} 本地冷却回放豁免为 {@code ALREADY_DONE}。</li>
 *   <li>轮次：GameTaskCompleter 是任务循环里调用的静态工具，以「60 秒内无请求即视为新一轮」在
 *       {@link #beginRoundIfIdle()} 自动开轮，避免同一轮多条黑名单任务互相重置计数与熔断。</li>
 * </ul>
 */
public final class GameTaskCompleterRequestGate {

    /** 单轮最多请求次数（覆盖同轮多条黑名单任务）。 */
    private static final int MAX_ROUND_REQUESTS = 120;
    /** 最小请求间隔（毫秒）。 */
    private static final long MIN_INTERVAL_MS = 800L;
    /** 抖动幅度（毫秒）：稳定伪随机，避免机械固定节奏。 */
    private static final long JITTER_MS = 200L;
    /** 连续失败熔断阈值。 */
    private static final int MAX_CONSECUTIVE_FAILURES = 3;
    /** 同 key 单轮最多尝试次数（默认值；分类收紧见 {@link #maxAttemptsFor(String)}）。 */
    private static final int DEFAULT_MAX_ATTEMPTS_PER_KEY = 6;
    /** 距上一次请求超过该间隔即视为新一轮。 */
    private static final long ROUND_IDLE_RESET_MS = 60_000L;

    private static final MemberRequestGate GATE = new MemberRequestGate(
            "gameTaskCompleter",
            new MemberActionPacer(MAX_ROUND_REQUESTS, MIN_INTERVAL_MS, JITTER_MS, MAX_CONSECUTIVE_FAILURES),
            new MemberLoopGuard(MAX_ROUND_REQUESTS, 12, DEFAULT_MAX_ATTEMPTS_PER_KEY,
                    MAX_CONSECUTIVE_FAILURES, 3),
            GameTaskCompleterBudget::consume);

    private static volatile long lastRequestAt;

    private GameTaskCompleterRequestGate() {
    }

    /** 入口自动开轮：距上一次请求超过 60 秒（或首次调用）时重置并校验预算。 */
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
        GameTaskCompleterBudget.roll();
        lastRequestAt = System.currentTimeMillis();
    }

    /** 当前是否已熔断（风控 / 繁忙 / 终态 / 不支持 / 连续失败 / 单轮预算耗尽）。 */
    public static boolean isStopped() {
        return GATE.isStopped();
    }

    /**
     * 请求前门控：未熔断 + 同 key 本轮尝试未超上限 + 对应分类每日预算未超限。
     *
     * @param key      接口 + 关键参数（appId / eventId 等）
     * @param category {@code MemberActionBudget.CAT_GAMECOMPLETE_*} 分类
     */
    public static boolean allow(String key, String category) {
        if (GATE.isStopped()) {
            return false;
        }
        if (!GATE.tryRequest(key, maxAttemptsFor(category)) || !GATE.consumeBudget(category)) {
            return false;
        }
        lastRequestAt = System.currentTimeMillis();
        return true;
    }

    /** 同 key 单轮尝试上限：查询放宽，动作/跳转收紧。 */
    static int maxAttemptsFor(String category) {
        if (MemberActionBudget.CAT_GAMECOMPLETE_QUERY.equals(category)) {
            return 4;
        }
        if (MemberActionBudget.CAT_GAMECOMPLETE_ACTION.equals(category)) {
            return 3;
        }
        if (MemberActionBudget.CAT_GAMECOMPLETE_THIRD.equals(category)) {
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

    /** 直接登记一次已解析响应。 */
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

    /** 请求后按统一节拍等待（熔断后不再等待）。 */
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

    /** 熔断原因摘要（日志用）。 */
    public static String stopDetail() {
        MemberActionPacer.StopReason pr = GATE.pacerStopReason();
        MemberLoopGuard.StopReason gr = GATE.guardStopReason();
        return (gr == null ? "" : "guard=" + gr) + (pr == null ? "" : " pacer=" + pr);
    }

    /** 结果分级：委托共享策略；{@code success:true} 成功，{@code serverGuardReplay} 回放豁免。 */
    static MemberResultPolicy.Outcome classify(JSONObject jo) {
        if (jo == null) {
            return MemberResultPolicy.Outcome.UNKNOWN;
        }
        if (jo.optBoolean("serverGuardReplay", false)) {
            return MemberResultPolicy.Outcome.ALREADY_DONE;
        }
        if (jo.optBoolean("success", false)) {
            return MemberResultPolicy.Outcome.SUCCESS;
        }
        MemberResultPolicy.Outcome shared = MemberResultPolicy.classify(jo);
        if (shared != MemberResultPolicy.Outcome.UNKNOWN) {
            return shared;
        }
        JSONArray ret = jo.optJSONArray("ret");
        String retText = ret == null || ret.length() == 0 ? "" : ret.optString(0, "");
        if (retText.startsWith("SUCCESS")) {
            return MemberResultPolicy.Outcome.SUCCESS;
        }
        if (jo.has("success") && !jo.optBoolean("success", true)) {
            return MemberResultPolicy.Outcome.RETRYABLE;
        }
        return shared;
    }
}
