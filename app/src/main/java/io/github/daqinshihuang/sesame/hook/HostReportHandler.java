package io.github.daqinshihuang.sesame.hook;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import fi.iki.elonen.NanoHTTPD;
import io.github.daqinshihuang.sesame.BuildConfig;
import io.github.daqinshihuang.sesame.data.Model;
import io.github.daqinshihuang.sesame.data.task.ModelTask;
import io.github.daqinshihuang.sesame.util.ModuleStats;
import io.github.daqinshihuang.sesame.util.ServerGuard;
import io.github.daqinshihuang.sesame.util.Status;
import io.github.daqinshihuang.sesame.util.TodayLedger;
import io.github.daqinshihuang.sesame.util.idMap.UserIdMap;

/**
 * 今日概览快照：把「限停状态、各模块最近一次执行、接口冷却、今日次数」一次返回给模块 App。
 *
 * <p>为什么要有这个接口：这些状态都只存在于宿主进程内存里（注入在支付宝进程内），
 * 模块 App 是另一个进程，读不到；以前用户只能翻日志逐条拼，还经常把
 * 「每日次数上限」「接口 102 冷却」「风控限停」误判成功能失效。
 *
 * <p>默认模式只读：不触发任务、不改冷却、不写盘；clearCooldown 模式仅提供手动清除冷却的 POST 入口。
 * 令牌校验沿用 {@link BaseHandler}，无令牌 401。
 * <p>数据边界：只返回模块名与状态，不返回请求体、不返回账号列表。
 */
public class HostReportHandler extends BaseHandler {
    private final String mode;

    public HostReportHandler(String secretToken) {
        this(secretToken, "snapshot");
    }

    public HostReportHandler(String secretToken, String mode) {
        super(secretToken);
        this.mode = mode;
    }

    @Override
    protected NanoHTTPD.Response onGet(NanoHTTPD.IHTTPSession session) {
        if ("clearCooldown".equals(mode)) {
            return methodNotAllowed();
        }
        Map<String, Object> data = new HashMap<>();
        long now = System.currentTimeMillis();
        data.put("generatedAt", now);
        data.put("version", BuildConfig.VERSION_NAME);
        // 回环端口可能被其它服务占用，App 侧靠这个字段确认应答来源
        data.put("app", BuildConfig.APPLICATION_ID);
        String uid = UserIdMap.getCurrentUid();
        uid = uid == null ? "" : uid;
        data.put("uid", uid);
        data.put("online", !ApplicationHook.isOffline());

        // 全局限停：页面顶部状态条靠这块决定红/黄/绿
        Map<String, Object> suspend = new HashMap<>();
        boolean suspended = ServerGuard.isSuspended();
        suspend.put("active", suspended);
        if (suspended) {
            suspend.put("kind", String.valueOf(ServerGuard.suspendKind()));
            suspend.put("tip", ServerGuard.suspendTip());
            suspend.put("until", ServerGuard.suspendUntil());
        }
        data.put("suspend", suspend);

        // 各模块最近一次执行：同时带实时开关状态；尚未调度过的模块也补齐，供分类页完整展示
        Map<String, Boolean> enabledByName = new HashMap<>();
        for (Model model : Model.getModelList()) {
            if (model instanceof ModelTask) {
                enabledByName.put(model.getName(), Boolean.TRUE.equals(model.isEnable()));
            }
        }
        List<Map<String, Object>> modules = new ArrayList<>();
        Set<String> recordedModules = new HashSet<>();
        for (TodayLedger.Entry entry : TodayLedger.snapshot()) {
            // 同名模块可能留着上一切号的记录，绝不能把旧账号的今日明细展示给新账号。
            if (!uid.equals(entry.uid)) {
                continue;
            }
            Map<String, Object> item = new HashMap<>();
            item.put("name", entry.module);
            item.put("state", entry.state);
            item.put("at", entry.at);
            item.put("costMs", entry.costMs);
            item.put("reason", entry.reason);
            // 本轮实际操作条数与「是否仍有待完成/待领取」：用来区分「真做了」和「检查一遍就结束」
            item.put("actions", entry.actions);
            item.put("unresolved", entry.unresolved);
            List<Map<String, Object>> details = new ArrayList<>();
            for (TodayLedger.Detail detail : entry.details) {
                Map<String, Object> detailItem = new HashMap<>();
                detailItem.put("kind", detail.kind);
                detailItem.put("text", detail.text);
                details.add(detailItem);
            }
            item.put("details", details);
            List<Map<String, Object>> totals = new ArrayList<>();
            for (TodayLedger.Total total : entry.totals.values()) {
                Map<String, Object> totalItem = new HashMap<>();
                totalItem.put("label", total.label);
                totalItem.put("value", total.value);
                totalItem.put("unit", total.unit);
                totals.add(totalItem);
            }
            item.put("totals", totals);
            item.put("snapshots", new HashMap<>(entry.snapshots));
            Boolean enabled = enabledByName.get(entry.module);
            item.put("enabled", enabled == null ? !"未开启".equals(entry.reason) : enabled);
            modules.add(item);
            recordedModules.add(entry.module);
        }
        for (Map.Entry<String, Boolean> module : enabledByName.entrySet()) {
            if (recordedModules.contains(module.getKey())) {
                continue;
            }
            boolean enabled = Boolean.TRUE.equals(module.getValue());
            Map<String, Object> item = new HashMap<>();
            item.put("name", module.getKey());
            item.put("state", TodayLedger.SKIPPED);
            item.put("at", 0L);
            item.put("costMs", 0L);
            item.put("reason", enabled ? "本次启动以来未执行" : "未开启");
            item.put("actions", -1);
            item.put("unresolved", false);
            item.put("enabled", enabled);
            modules.add(item);
        }
        data.put("modules", modules);

        // 接口冷却：只给展示名与剩余毫秒，App 侧自己算分钟
        List<Map<String, Object>> cooldowns = new ArrayList<>();
        for (ServerGuard.Cooldown cooldown : ServerGuard.cooldownSnapshot()) {
            Map<String, Object> item = new HashMap<>();
            item.put("name", cooldown.name);
            item.put("until", cooldown.until);
            item.put("remainMs", Math.max(0L, cooldown.until - now));
            cooldowns.add(item);
        }
        data.put("cooldowns", cooldowns);

        // 今日次数：只给聚合值，不暴露内部任务键
        Map<String, Object> counters = new HashMap<>();
        try {
            counters.put("gameTaskToday", Status.getGameTaskSubmitTotalToday());
        } catch (Throwable t) {
            // 状态文件不可读时不影响其它段落展示
            counters.put("gameTaskToday", -1);
        }
        try {
            // 今日已收能量：概览页直接展示，不必让用户翻日志
            counters.put("energyToday", io.github.daqinshihuang.sesame.util.Statistics.getDayCollected());
        } catch (Throwable t) {
            counters.put("energyToday", 0);
        }
        data.put("counters", counters);

        // 当日耗时/失败率统计：按累计耗时倒序，页面据此展示 TOP 与受限/1009 次数
        List<Map<String, Object>> moduleStats = new ArrayList<>();
        for (ModuleStats.Stat stat : ModuleStats.snapshot()) {
            Map<String, Object> item = new HashMap<>();
            item.put("name", stat.module);
            item.put("runs", stat.runs);
            item.put("done", stat.done);
            item.put("failed", stat.failed);
            item.put("cancelled", stat.cancelled);
            item.put("restricted", stat.restricted);
            item.put("risk", stat.risk);
            item.put("totalMs", stat.totalMs);
            item.put("maxMs", stat.maxMs);
            item.put("avgMs", stat.avgMs());
            moduleStats.add(item);
        }
        data.put("moduleStats", moduleStats);

        return ok(data);
    }

    @Override
    protected NanoHTTPD.Response onPost(NanoHTTPD.IHTTPSession session, String body) {
        if (!"clearCooldown".equals(mode)) {
            return methodNotAllowed();
        }
        Map<String, Object> data = new HashMap<>();
        data.put("status", "ok");
        data.put("cleared", ServerGuard.clearAllInterfaceCooldowns());
        return ok(data);
    }
}
