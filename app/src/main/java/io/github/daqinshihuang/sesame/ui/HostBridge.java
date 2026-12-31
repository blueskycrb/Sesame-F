package io.github.daqinshihuang.sesame.ui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import java.security.SecureRandom;

import androidx.core.content.ContextCompat;
import io.github.daqinshihuang.sesame.BuildConfig;
import java.util.Locale;

/**
 * 模块 App 与宿主（支付宝进程）之间的唯一通道，只走广播：经 {@code sesame_f.pair.request}
 * 配对拿到令牌，之后每个动作都带令牌并用 {@code setPackage} 定向投给宿主。
 * <p>不走回环 HTTP：127.0.0.1 的 socket 同样要 INTERNET 权限，而本 APK 不申请网络权限。
 */
public final class HostBridge {
    private static final String TAG = "HostBridge";
    private static final String HOST_PACKAGE = "com.eg.android.AlipayGphone";
    private static final String ACTION_PAIR_REQUEST = HOST_PACKAGE + ".sesame_f.pair.request";
    private static final String ACTION_PAIR_RESULT = BuildConfig.APPLICATION_ID + ".pair.result";
    /** 宿主状态回包：宿主进程活着且令牌已解析时才会发出，可作为探活信号 */
    private static final String ACTION_STATUS_REPLY = BuildConfig.APPLICATION_ID + ".status";
    private static final String ACTION_CONTROL = HOST_PACKAGE + ".sesame_f.control";
    private static final String SP_NAME = "sesame_f_host_bridge";
    private static final String KEY_TOKEN = "token";
    /** 宿主本地 HTTP 的实际端口：8080 被占用时宿主会换备用端口，配对回包会带过来 */
    private static final String KEY_PORT = "http_port";
    /** 配对回包的等待窗口：宿主没在跑时没必要一直挂着 receiver */
    private static final long PAIR_TIMEOUT_MS = 10_000L;

    private HostBridge() {
    }

    /** 读取已配对的令牌；没配对过返回 null（调用方据此引导用户先打开支付宝） */
    public static String getToken(Context context) {
        if (context == null) {
            return null;
        }
        String token = prefs(context).getString(KEY_TOKEN, null);
        return token != null && token.length() == 64 ? token : null;
    }

    public static boolean isPaired(Context context) {
        return getToken(context) != null;
    }

    /** 宿主本地 HTTP 端口；未配对或宿主未上报时返回 0，调用方回退默认 8080 */
    public static int getPort(Context context) {
        if (context == null) {
            return 0;
        }
        int port = prefs(context).getInt(KEY_PORT, 0);
        return port > 0 && port <= 65535 ? port : 0;
    }

    /**
     * 撤销共享目录里的令牌副本（关闭「抓包记录」时）。App 可直接删，不经宿主：宿主侧删除要走
     * {@code reloadConfig} 广播，未配对、宿主未运行或频控命中时都不生效。
     */
    public static void revokeMirrorToken(Context context) {
        if (context == null) {
            return;
        }
        try {
            java.io.File mirror = io.github.daqinshihuang.sesame.util.FileUtil.getLegacyHttpTokenFile();
            if (mirror.exists() && !mirror.delete()) {
                android.util.Log.w(TAG, "revoke mirror token failed: " + mirror);
            }
        } catch (Throwable t) {
            android.util.Log.w(TAG, "revoke mirror token failed", t);
        }
    }

    /** 忘记令牌：令牌被宿主重置或鉴权一直失败时调用，之后需要重新配对 */
    public static void clearToken(Context context) {
        if (context != null) {
            prefs(context).edit().remove(KEY_TOKEN).apply();
            onStorageStatus(context, false);
        }
    }

    /** 未配对时发起一次配对；已配对直接返回（幂等，可放心在每次进前台时调用） */
    public static void ensurePaired(Context context) {
        if (context == null || isPaired(context)) {
            return;
        }
        requestPair(context.getApplicationContext());
    }

    /** 主动配对：发随机 challenge，校验宿主定向回包后才落盘，防止别的应用塞假令牌 */
    public static void requestPair(Context context) {
        if (context == null) {
            return;
        }
        final Context app = context.getApplicationContext();
        final String challenge = randomHex(16);
        final BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent intent) {
                try {
                    if (!challenge.equals(intent.getStringExtra("challenge"))) {
                        android.util.Log.w(TAG, "pair result challenge mismatch");
                        return;
                    }
                    String token = intent.getStringExtra("token");
                    if (token == null || token.length() != 64) {
                        android.util.Log.w(TAG, "pair result token malformed");
                        return;
                    }
                    prefs(app).edit().putString(KEY_TOKEN, token).apply();
                    int port = intent.getIntExtra("port", 0);
                    if (port > 0 && port <= 65535) {
                        prefs(app).edit().putInt(KEY_PORT, port).apply();
                    }
                    android.util.Log.i(TAG, "paired with host");
                } finally {
                    unregisterQuietly(app, this);
                }
            }
        };
        IntentFilter filter = new IntentFilter(ACTION_PAIR_RESULT);
        try {
            // 宿主在另一个进程，回包必须跨进程接收 ⇒ EXPORTED；低版本由兼容层忽略该参数
            ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_EXPORTED);
        } catch (Throwable t) {
            android.util.Log.w(TAG, "register pair receiver failed", t);
            return;
        }
        Intent request = new Intent(ACTION_PAIR_REQUEST);
        // 定向：不设包名会被同设备任意应用收到
        request.setPackage(HOST_PACKAGE);
        // 宿主被系统冻结/停止时也要能收到配对请求，否则表现为"改了设置要等重启才生效"
        request.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
        request.putExtra("challenge", challenge);
        try {
            app.sendBroadcast(request);
        } catch (Throwable t) {
            android.util.Log.w(TAG, "send pair request failed", t);
        }
        new Handler(Looper.getMainLooper()).postDelayed(() -> unregisterQuietly(app, receiver), PAIR_TIMEOUT_MS);
    }

    /**
     * 探活：向宿主发一次 {@code status}，等它的定向回包。
     *
     * <p>比读进程列表可靠：Android 5.1 起 {@code getRunningAppProcesses} 只返回自己的进程，
     * 而回环端口又可能被别的应用占用；状态回包只可能由活着的宿主进程发出。
     * 未配对也能探活（宿主对 {@code status} 不校验令牌，只回送状态）。
     *
     * <p><b>会阻塞到超时，必须在子线程调用。</b>
     *
     * @return true 表示宿主在线
     */
    public static boolean ping(Context context, long timeoutMs) {
        if (context == null) {
            return false;
        }
        final Context app = context.getApplicationContext();
        final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent intent) {
                latch.countDown();
            }
        };
        try {
            ContextCompat.registerReceiver(app, receiver,
                    new IntentFilter(ACTION_STATUS_REPLY), ContextCompat.RECEIVER_EXPORTED);
        } catch (Throwable t) {
            return false;
        }
        try {
            Intent probe = new Intent(ACTION_CONTROL).setPackage(HOST_PACKAGE).putExtra("op", "status");
            String token = getToken(app);
            if (token != null) {
                probe.putExtra("token", token);
            }
            // 宿主被系统冻结/停止时也要能收到，否则会把「能救活」误判成离线
            probe.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
            app.sendBroadcast(probe);
            return latch.await(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (Throwable t) {
            return false;
        } finally {
            unregisterQuietly(app, receiver);
        }
    }

    /**
     * 发受控动作，{@code op} 须是宿主白名单里的取值。
     *
     * @return 是否真的把广播发了出去（false：参数为空、尚未配对、广播发送异常）
     */
    public static boolean send(Context context, String op, String userId, String group, boolean exec) {
        return send(context, op, userId, group, null, exec);
    }

    /** 带 data 的重载：扩展页的走路路径 ID 这类参数走这里 */
    public static boolean send(Context context, String op, String userId, String group, String data,
                            boolean exec) {
        if (context == null || op == null) {
            return false;
        }
        final Context app = context.getApplicationContext();
        String token = getToken(app);
        if (token == null) {
            // 还没有令牌：先配对，用户下次操作时通常就通了；本次未发出，调用方需要如实提示
            requestPair(app);
            return false;
        }
        return controlBroadcast(app, op, userId, group, data, exec, token);
    }

    /** 配置推送最小间隔：连点保存时避免连续发大广播 */
    private static volatile long lastConfigPushAt = 0L;
    private static final long CONFIG_PUSH_MIN_INTERVAL_MS = 3000L;

    /** 载荷上限：广播 extras 走 Binder，超过 1MB 会抛 TransactionTooLargeException 把模块自己带崩 */
    /**
     * 单条广播上限。取 384KB 是为了少切几片——片与片之间有 1 秒频控强制间隔，
     * 每多一片就多等 1.3 秒；大配置过去要切 9 片、耗时 10 秒以上。
     */
    private static final int CONFIG_PUSH_MAX_CHARS = 384 * 1024;

    /** 兜底上限：大包被 Binder 事务或宿主拒收时，降到 192KB 重新切片重发。 */
    private static final int CONFIG_PUSH_FALLBACK_CHARS = 192 * 1024;

    /**
     * 整包推送的串行锁。
     * <p>onPause 推送、保存后推送、导入后推送可能同时进入；每轮分片之间要 sleep 1.3 秒，
     * 一旦两轮交错，宿主按 total 收片就会撞上 1 秒频控丢片、把两轮的分片拼成半份配置，
     * 表现是「配置推了但没生效」。这里让它们排队。
     */
    private static final Object CONFIG_PUSH_LOCK = new Object();

    private static boolean needsConfigPush;
    private static long nextPushAt;
    private static final java.util.Map<String,String> confirmed = new java.util.HashMap<>();
    private static final Handler syncHandler = new Handler(Looper.getMainLooper());
    private static Runnable pendingPush;
    private static boolean sending;
    private static int generation;

    public static synchronized void onStorageStatus(Context context, boolean fallback) {
        if (needsConfigPush == fallback) return;
        needsConfigPush = fallback;
        generation++;
        confirmed.clear();
        sending = false;
        if (pendingPush != null) syncHandler.removeCallbacks(pendingPush);
        pendingPush = null;
        if (fallback) pushConfig(context);
    }

    public static synchronized void pushConfig(Context context) {
        if (!needsConfigPush || context == null) return;
        Context app = context.getApplicationContext();
        String token = getToken(app);
        if (token == null) return;
        long delay = nextPushAt - android.os.SystemClock.elapsedRealtime();
        if (sending || delay > 0) {
            if (pendingPush == null) {
                pendingPush = () -> {
                    synchronized (HostBridge.class) {
                        pendingPush = null;
                        pushConfig(app);
                    }
                };
                syncHandler.postDelayed(pendingPush, Math.max(1000L, delay));
            }
            return;
        }
        sending = true;
        int sentGeneration = generation;
        nextPushAt = android.os.SystemClock.elapsedRealtime() + CONFIG_PUSH_MIN_INTERVAL_MS;
        new Thread(() -> {
            synchronized (CONFIG_PUSH_LOCK) {
                sendChangedConfig(app, token, sentGeneration);
            }
        }, "Sesame-AutoConfig").start();
    }

    private static void sendChangedConfig(Context app, String token, int sentGeneration) {
        try {
            org.json.JSONObject files = new org.json.JSONObject();
            collectConfig(io.github.daqinshihuang.sesame.util.FileUtil.MAIN_DIRECTORY_FILE, "", files, 0);
            synchronized (HostBridge.class) {
                if (generation != sentGeneration || !needsConfigPush) return;
                java.util.Map<String,String> changes = ConfigPushDiff.changed(files, confirmed);
                String payload = new org.json.JSONObject().put("files", files).toString();
                if (changes.isEmpty() || payload.length() > CONFIG_PUSH_MAX_CHARS) {
                    sending = false;
                    if (!changes.isEmpty()) android.util.Log.w(TAG, "Automatic config sync exceeds size limit");
                    return;
                }
                Intent request = new Intent(ACTION_CONTROL).setPackage(HOST_PACKAGE)
                        .putExtra("op", "pushConfig").putExtra("token", token).putExtra("data", payload);
                app.sendOrderedBroadcast(request, null, new BroadcastReceiver() {
                    @Override public void onReceive(Context ignored, Intent intent) {
                        synchronized (HostBridge.class) {
                            if (sentGeneration != generation) return;
                            sending = false;
                            if (getResultCode() == android.app.Activity.RESULT_OK) confirmed.putAll(changes);
                        }
                    }
                }, syncHandler, android.app.Activity.RESULT_CANCELED, null, null);
            }
        } catch (Exception e) {
            synchronized (HostBridge.class) {
                if (generation == sentGeneration) sending = false;
            }
            android.util.Log.w(TAG, "Automatic config sync failed", e);
        }
    }

    /**
     * 立即推送一次配置，不做节流。
     * <p>供「配置导入」这类必须先让宿主拿到文件、再让宿主重载的流程使用：
     * 导入只写了 App 侧目录，而两个进程的主目录可能不同（Android 17 宿主会降级到私有目录），
     * 只发 restart 的话宿主重读的还是它自己那份旧文件，会按「新账号」建默认配置。
     *
     * @return 是否真的发出了推送（false：未配对、没有可推文件或载荷超限）
     */
    public static boolean pushConfigNow(Context context) {
        return pushConfigNow(context, null, false);
    }

    /**
     * 推送配置并可要求宿主在写入完成后重载执行。配对尚未完成时等待本次配对结果，
     * 不再把“已发起配对”误当成本次导入失败的原因。
     */
    public static boolean pushConfigNow(Context context, String userId, boolean exec) {
        if (context == null) {
            return false;
        }
        final Context app = context.getApplicationContext();
        String token = awaitPair(app);
        if (token == null) {
            return false;
        }
        // 分片推送必须独占：并发进来的另一轮会把分片交错发出去，宿主收不齐就会丢配置
        synchronized (CONFIG_PUSH_LOCK) {
            return pushConfigLocked(app, userId, exec, token);
        }
    }

    /** 真正执行一次整包/分片推送；调用方必须持有 {@link #CONFIG_PUSH_LOCK}。 */
    private static boolean pushConfigLocked(Context app, String userId, boolean exec, String token) {
        try {
            org.json.JSONObject files = new org.json.JSONObject();
            int total = collectConfig(io.github.daqinshihuang.sesame.util.FileUtil.MAIN_DIRECTORY_FILE, "", files, 0);
            if (total == 0) {
                return false;
            }
            String payload = files.toString();
            if (payload.length() + 16 <= CONFIG_PUSH_MAX_CHARS) {
                org.json.JSONObject root = new org.json.JSONObject();
                root.put("files", files);
                lastConfigPushAt = System.currentTimeMillis();
                return controlBroadcast(app, "pushConfig", userId, null, root.toString(), exec, token);
            }
            /*
             * 超过单条广播上限时不再整包丢弃：按文件切成多片发，最后一片带 exec。
             * 以前这里直接 return false，大配置（全局配置一次性下发尤其容易超）永远送不到宿主，
             * 宿主就只能反复按默认配置启动，看起来就是「反复重启 / 改了没生效」。
             */
            java.util.List<org.json.JSONObject> batches = splitConfigBatches(files);
            int parts = batches.size();
            android.util.Log.i(TAG, "push config split into " + parts + " parts: " + payload.length());
            boolean ok = sendConfigBatches(app, userId, batches, exec, token);
            if (!ok && parts > 0) {
                // 兜底：384KB 的大包可能超过 Binder 事务或宿主承载，降到 192KB 重新切分重发一次，
                // 宁可多发几片，也不能像旧版那样整包丢掉（表现为「改了没生效、反复按默认配置启动」）
                android.util.Log.w(TAG, "config push failed at " + CONFIG_PUSH_MAX_CHARS + "B, retry with fallback");
                java.util.List<org.json.JSONObject> safe = splitConfigBatches(files, CONFIG_PUSH_FALLBACK_CHARS);
                android.util.Log.i(TAG, "fallback split into " + safe.size() + " parts");
                ok = sendConfigBatches(app, userId, safe, exec, token);
            }
            return ok;
        } catch (Throwable t) {
            android.util.Log.w(TAG, "push config failed", t);
            return false;
        }
    }

    /** 逐片发送配置，片间留 1.3 秒避开宿主 1 秒频控；任一片失败即判定整体失败。 */
    private static boolean sendConfigBatches(Context app, String userId,
                                             java.util.List<org.json.JSONObject> batches,
                                             boolean exec, String token) {
        int parts = batches.size();
        try {
            for (int i = 0; i < parts; i++) {
                org.json.JSONObject root = new org.json.JSONObject();
                root.put("files", batches.get(i));
                root.put("part", i + 1);
                root.put("total", parts);
                boolean sent = controlBroadcast(app, "pushConfig", userId, null, root.toString(),
                        exec && i == parts - 1, token);
                if (!sent) {
                    return false;
                }
                if (i < parts - 1) {
                    Thread.sleep(1300L);
                }
            }
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Throwable t) {
            // Binder 事务超限等异常一律按失败返回，交给上层降级重发，不让配置整包丢掉
            android.util.Log.w(TAG, "sendConfigBatches failed: " + t.getClass().getSimpleName());
            return false;
        }
    }

    /** 把整包配置按总字符数切成若干片，每片都远小于单条广播上限。 */
    private static java.util.List<org.json.JSONObject> splitConfigBatches(org.json.JSONObject files) {
        return splitConfigBatches(files, CONFIG_PUSH_MAX_CHARS);
    }

    /** 按给定上限切批：上限取一半作为单片目标，留出 JSON 包装的余量。 */
    private static java.util.List<org.json.JSONObject> splitConfigBatches(org.json.JSONObject files, int maxChars) {
        int limit = Math.max(32 * 1024, maxChars / 2);
        java.util.List<org.json.JSONObject> batches = new java.util.ArrayList<>();
        org.json.JSONObject current = new org.json.JSONObject();
        int size = 0;
        java.util.Iterator<String> keys = files.keys();
        while (keys.hasNext()) {
            String rel = keys.next();
            String content = files.optString(rel, "");
            int cost = org.json.JSONObject.quote(rel).length() + org.json.JSONObject.quote(content).length() + 2;
            if (cost + 64 > CONFIG_PUSH_MAX_CHARS) throw new IllegalArgumentException("Single config exceeds broadcast budget");
            if (size > 0 && size + cost > limit) {
                batches.add(current);
                current = new org.json.JSONObject();
                size = 0;
            }
            try {
                current.put(rel, content);
            } catch (org.json.JSONException e) {
                continue;
            }
            size += cost;
        }
        if (size > 0) {
            batches.add(current);
        }
        if (batches.isEmpty()) {
            batches.add(files);
        }
        return batches;
    }

    /** 在导入后台线程内等待本次配对完成，拿到令牌后继续同一轮推送。 */
    private static String awaitPair(Context app) {
        String token = getToken(app);
        if (token != null) {
            return token;
        }
        requestPair(app);
        long deadline = System.currentTimeMillis() + PAIR_TIMEOUT_MS;
        while (System.currentTimeMillis() < deadline) {
            token = getToken(app);
            if (token != null) {
                return token;
            }
            try {
                Thread.sleep(100L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            }
        }
        return null;
    }

    /**
     * 只推用户配置与需要跨进程保留的手动数据。
     * 统计、运行状态、接口缓存和任务快照由宿主自行维护，不能拿界面侧旧副本覆盖。
     */
    private static boolean isConfigPushPath(String path) {
        if ("appConfig.json".equals(path) || "config_v2.json".equals(path)
                || "global_config_v2.json".equals(path) || "token_config.json".equals(path)
                || "accountIndex.json".equals(path) || "friendWatch.json".equals(path)
                || "config/config_common.json".equals(path)) {
            return true;
        }
        // 旧版账号配置迁移前也允许送达宿主
        if (path.startsWith("config/config_v2-") && path.endsWith(".json")
                && path.indexOf('/', 7) < 0) {
            return true;
        }
        if (!path.startsWith("config/")) {
            return false;
        }
        String accountPath = path.substring(7);
        int slash = accountPath.indexOf('/');
        if (slash <= 0 || slash != accountPath.lastIndexOf('/')) {
            return false;
        }
        String name = accountPath.substring(slash + 1);
        return "config_v2.json".equals(name) || "memberBenefit.json".equals(name)
                || "memberBenefitDetail.json".equals(name) || "friendWatch.json".equals(name);
    }

    /** 收集允许推送的 JSON，最多覆盖 config/账号/ 这一层 */
    private static int collectConfig(java.io.File dir, String prefix, org.json.JSONObject out, int depth) {
        if (dir == null || depth > 2) {
            return 0;
        }
        java.io.File[] list = dir.listFiles();
        if (list == null) {
            return 0;
        }
        int count = 0;
        for (java.io.File f : list) {
            String name = f.getName();
            if (f.isDirectory()) {
                if ("log".equals(name) || "bak".equals(name)) {
                    continue;
                }
                count += collectConfig(f, prefix + name + "/", out, depth + 1);
                continue;
            }
            String relativePath = prefix + name;
            if (!name.endsWith(".json") || (!isConfigPushPath(relativePath) && !ConfigPushDiff.allowed(relativePath))) {
                continue;
            }
            long len = f.length();
            if (len <= 0 || len > 256 * 1024) {
                continue;
            }
            String content = io.github.daqinshihuang.sesame.util.FileUtil.readFromFile(f);
            if (content == null || content.isEmpty()) {
                continue;
            }
            try {
                out.put(relativePath, content);
                count++;
            } catch (org.json.JSONException ignored) {
                // 单个键写入失败不应影响其他配置文件
            }
        }
        return count;
    }

    private static boolean controlBroadcast(Context app, String op, String userId, String group,
                                           String data, boolean exec, String token) {
        try {
            Intent intent = new Intent(ACTION_CONTROL);
            // 必须定向：隐式广播会把带令牌的 Intent 投给所有注册方
            intent.setPackage(HOST_PACKAGE);
            intent.putExtra("token", token);
            intent.putExtra("op", op);
            if (userId != null && !userId.isEmpty()) {
                intent.putExtra("userId", userId);
            }
            if (group != null && !group.isEmpty()) {
                intent.putExtra("group", group);
            }
            if (data != null && !data.isEmpty()) {
                intent.putExtra("data", data);
            }
            if (exec) {
                intent.putExtra("exec", true);
            }
            // 同上：停止态宿主也要收到控制广播
            intent.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
            app.sendBroadcast(intent);
            return true;
        } catch (Throwable t) {
            android.util.Log.w(TAG, "control broadcast " + op + " failed", t);
            return false;
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(SP_NAME, Context.MODE_PRIVATE);
    }

    private static void unregisterQuietly(Context context, BroadcastReceiver receiver) {
        try {
            context.unregisterReceiver(receiver);
        } catch (Throwable ignored) {
            // 已注销或从未注册成功
        }
    }

    private static String randomHex(int bytes) {
        byte[] raw = new byte[bytes];
        new SecureRandom().nextBytes(raw);
        StringBuilder sb = new StringBuilder(bytes * 2);
        for (byte b : raw) {
            sb.append(String.format(Locale.ROOT, "%02x", b));
        }
        return sb.toString();
    }
}
