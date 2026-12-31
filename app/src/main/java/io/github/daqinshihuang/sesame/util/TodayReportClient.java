package io.github.daqinshihuang.sesame.util;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.daqinshihuang.sesame.BuildConfig;
import io.github.daqinshihuang.sesame.ui.HostBridge;

/**
 * 今日概览的取数端：从宿主本地 HTTP 拿一份只读快照。
 *
 * <p>这些状态（限停、各模块最近执行、接口冷却、今日次数）都只在宿主进程内存里，
 * 模块 App 读不到，必须跨进程取。接口和日志拉取一样走回环 + 令牌，
 * 端口优先用配对时宿主上报的值，失败再按候选端口试。
 *
 * <p>只在用户打开页面或点刷新时调用一次，不做轮询。
 */
public final class TodayReportClient {

    /** 候选端口：与宿主 ModuleHttpServerManager 的首选/备用保持一致 */
    private static final int[] PORT_CANDIDATES = {8080, 18081, 18082, 18083, 18084, 18085};
    /** 响应上限：快照只有几 KB，留足余量但防止异常响应撑爆内存 */
    private static final int MAX_BODY = 512 * 1024;

    private TodayReportClient() {
    }

    /** 一份快照 */
    public static final class Report {
        public long generatedAt;
        public String version = "";
        /** 应答方包名：用于确认应答来自本应用，空串表示旧版宿主未上报 */
        public String app = "";
        public String uid = "";
        public boolean online = true;
        public boolean suspended;
        public String suspendKind = "";
        public String suspendTip = "";
        public long suspendUntil;
        /** 今日游戏/链接任务执行总次数；-1 表示宿主未能读到状态文件 */
        public int gameTaskToday;
        /** 今日已收能量（g）；宿主未上报时为 -1 */
        public int energyToday = -1;
        public final List<Module> modules = new ArrayList<>();
        public final List<Cooldown> cooldowns = new ArrayList<>();
        /** 当日按耗时倒序的模块统计；宿主未上报时为空 */
        public final List<ModuleStat> moduleStats = new ArrayList<>();
    }

    /** 单个模块的当日累计：轮数、结果、耗时与受限/风控次数 */
    public static final class ModuleStat {
        public String name = "";
        public int runs;
        public int done;
        public int failed;
        public int cancelled;
        public int restricted;
        public int risk;
        public long totalMs;
        public long maxMs;
        public long avgMs;
    }

    /** 单个模块最近一次执行 */
    public static final class Module {
        public String name = "";
        public String state = "";
        public boolean enabled;
        public long at;
        public long costMs;
        public String reason = "";
        /** 本轮实际操作条数；-1 表示宿主未上报（旧宿主） */
        public int actions = -1;
        /** 本轮结束时是否仍有待完成 / 待领取 */
        public boolean unresolved;
        /** 实际累计只含服务端已确认结果；预计、待支付和失败在 details 中单列。 */
        public final List<Total> totals = new ArrayList<>();
        public final List<Detail> details = new ArrayList<>();
        public final Map<String, String> snapshots = new LinkedHashMap<>();
    }

    public static final class Total {
        public String label = "";
        public long value;
        public String unit = "";
    }

    public static final class Detail {
        public String kind = "";
        public String text = "";
    }

    /** 单个接口冷却 */
    public static final class Cooldown {
        public String name = "";
        public long remainMs;
    }

    /**
     * 拉取快照。
     *
     * @throws SecurityException 令牌失效（宿主私有目录被清过/重新配对过），调用方应清掉本地令牌
     * @throws Exception         宿主未响应或端口都不通
     */
    public static Report fetch(Context context) throws Exception {
        String token = context == null ? null : HostBridge.getToken(context);
        if (token == null) {
            throw new SecurityException("尚未与宿主配对");
        }
        Throwable last = null;
        for (int port : candidatePorts(context)) {
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL("http://127.0.0.1:" + port + "/today")
                        .openConnection();
                connection.setConnectTimeout(1500);
                connection.setReadTimeout(5000);
                connection.setRequestProperty("Authorization", "Bearer " + token);
                int code = connection.getResponseCode();
                if (code == HttpURLConnection.HTTP_UNAUTHORIZED) {
                    throw new SecurityException("宿主拒绝了令牌");
                }
                if (code != HttpURLConnection.HTTP_OK) {
                    last = new IllegalStateException("HTTP " + code);
                    continue;
                }
                String body = new String(FileUtil.readAllBytes(connection.getInputStream(), MAX_BODY), "UTF-8");
                Report report = parse(body);
                // 端口上应答的不是本应用（同一端口可能被其它服务占用）：丢弃这份数据，换下一个
                if (!report.app.isEmpty() && !report.app.equals(BuildConfig.APPLICATION_ID)) {
                    last = new IllegalStateException("端口 " + port + " 的应答不是本应用：" + report.app);
                    continue;
                }
                return report;
            } catch (SecurityException se) {
                throw se;
            } catch (Throwable t) {
                // 端口不对或宿主没在跑：换下一个候选
                last = t;
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        }
        throw new IllegalStateException(last == null ? "宿主未响应" : "宿主未响应：" + last.getMessage());
    }

    /**
     * 清除宿主内全部接口冷却。
     *
     * @return 实际清除的冷却条数
     * @throws SecurityException 令牌失效，与 {@link #fetch(Context)} 一致
     * @throws Exception         宿主未响应或端口都不通
     */
    public static int clearCooldowns(Context context) throws Exception {
        String token = context == null ? null : HostBridge.getToken(context);
        if (token == null) {
            throw new SecurityException("尚未与宿主配对");
        }
        Throwable last = null;
        for (int port : candidatePorts(context)) {
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL("http://127.0.0.1:" + port + "/today/clearCooldown")
                        .openConnection();
                connection.setRequestMethod("POST");
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(0);
                connection.setConnectTimeout(1500);
                connection.setReadTimeout(5000);
                connection.setRequestProperty("Authorization", "Bearer " + token);
                connection.getOutputStream().close();
                int code = connection.getResponseCode();
                if (code == HttpURLConnection.HTTP_UNAUTHORIZED) {
                    throw new SecurityException("宿主拒绝了令牌");
                }
                if (code != HttpURLConnection.HTTP_OK) {
                    last = new IllegalStateException("HTTP " + code);
                    continue;
                }
                String body = new String(FileUtil.readAllBytes(connection.getInputStream(), MAX_BODY), "UTF-8");
                return new JSONObject(body).getInt("cleared");
            } catch (SecurityException se) {
                throw se;
            } catch (Throwable t) {
                // 端口不对或宿主没在跑：换下一个候选
                last = t;
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        }
        throw new IllegalStateException(last == null ? "宿主未响应" : "宿主未响应：" + last.getMessage());
    }

    /** 配对时宿主上报的端口优先，其后补默认候选，去重后依次尝试 */
    private static List<Integer> candidatePorts(Context context) {
        Set<Integer> ports = new LinkedHashSet<>();
        int paired = context == null ? 0 : HostBridge.getPort(context);
        if (paired > 0 && paired <= 65535) {
            ports.add(paired);
        }
        for (int port : PORT_CANDIDATES) {
            ports.add(port);
        }
        return new ArrayList<>(ports);
    }

    static Report parse(String body) throws Exception {
        JSONObject root = new JSONObject(body);
        Report report = new Report();
        report.generatedAt = root.optLong("generatedAt", 0L);
        report.version = root.optString("version", "");
        report.app = root.optString("app", "");
        report.uid = root.optString("uid", "");
        report.online = root.optBoolean("online", true);

        JSONObject suspend = root.optJSONObject("suspend");
        if (suspend != null) {
            report.suspended = suspend.optBoolean("active", false);
            report.suspendKind = suspend.optString("kind", "");
            report.suspendTip = suspend.optString("tip", "");
            report.suspendUntil = suspend.optLong("until", 0L);
        }

        JSONArray modules = root.optJSONArray("modules");
        if (modules != null) {
            for (int i = 0; i < modules.length(); i++) {
                JSONObject item = modules.optJSONObject(i);
                if (item == null) {
                    continue;
                }
                Module module = new Module();
                module.name = item.optString("name", "");
                module.state = item.optString("state", "");
                module.reason = item.optString("reason", "");
                // 更新 App 后支付宝里的旧宿主可能尚未重启，旧快照没有 enabled。
                // 有执行记录的模块默认应视为启用；只有明确的“未开启”跳过记录例外。
                module.enabled = item.has("enabled")
                        ? item.optBoolean("enabled", false)
                        : !("skipped".equals(module.state) && "未开启".equals(module.reason));
                module.at = item.optLong("at", 0L);
                module.costMs = item.optLong("costMs", 0L);
                module.actions = item.optInt("actions", -1);
                module.unresolved = item.optBoolean("unresolved", false);
                JSONArray totals = item.optJSONArray("totals");
                if (totals != null) {
                    for (int j = 0; j < totals.length(); j++) {
                        JSONObject value = totals.optJSONObject(j);
                        if (value == null) {
                            continue;
                        }
                        Total total = new Total();
                        total.label = value.optString("label", "");
                        total.value = value.optLong("value", 0L);
                        total.unit = value.optString("unit", "");
                        module.totals.add(total);
                    }
                }
                JSONArray details = item.optJSONArray("details");
                if (details != null) {
                    for (int j = 0; j < details.length(); j++) {
                        JSONObject value = details.optJSONObject(j);
                        if (value == null) {
                            continue;
                        }
                        Detail detail = new Detail();
                        detail.kind = value.optString("kind", "");
                        detail.text = value.optString("text", "");
                        module.details.add(detail);
                    }
                }
                JSONObject snapshots = item.optJSONObject("snapshots");
                if (snapshots != null) {
                    java.util.Iterator<String> keys = snapshots.keys();
                    while (keys.hasNext()) {
                        String key = keys.next();
                        module.snapshots.put(key, snapshots.optString(key, ""));
                    }
                }
                report.modules.add(module);
            }
        }

        JSONArray cooldowns = root.optJSONArray("cooldowns");
        if (cooldowns != null) {
            for (int i = 0; i < cooldowns.length(); i++) {
                JSONObject item = cooldowns.optJSONObject(i);
                if (item == null) {
                    continue;
                }
                Cooldown cooldown = new Cooldown();
                cooldown.name = item.optString("name", "");
                cooldown.remainMs = item.optLong("remainMs", 0L);
                report.cooldowns.add(cooldown);
            }
        }

        JSONObject counters = root.optJSONObject("counters");
        report.gameTaskToday = counters == null ? 0 : counters.optInt("gameTaskToday", 0);
        report.energyToday = counters == null ? -1 : counters.optInt("energyToday", -1);

        JSONArray moduleStats = root.optJSONArray("moduleStats");
        if (moduleStats != null) {
            for (int i = 0; i < moduleStats.length(); i++) {
                JSONObject item = moduleStats.optJSONObject(i);
                if (item == null) {
                    continue;
                }
                ModuleStat stat = new ModuleStat();
                stat.name = item.optString("name", "");
                stat.runs = item.optInt("runs", 0);
                stat.done = item.optInt("done", 0);
                stat.failed = item.optInt("failed", 0);
                stat.cancelled = item.optInt("cancelled", 0);
                stat.restricted = item.optInt("restricted", 0);
                stat.risk = item.optInt("risk", 0);
                stat.totalMs = item.optLong("totalMs", 0L);
                stat.maxMs = item.optLong("maxMs", 0L);
                stat.avgMs = item.optLong("avgMs", 0L);
                report.moduleStats.add(stat);
            }
        }
        return report;
    }
}
