package io.github.daqinshihuang.sesame.util;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.daqinshihuang.sesame.data.TokenConfig;
import io.github.daqinshihuang.sesame.model.normal.base.BaseModel;
import io.github.daqinshihuang.sesame.ui.settings.CredentialPolicy;
import io.github.daqinshihuang.sesame.ui.settings.WriteResultPolicy;
import io.github.daqinshihuang.sesame.util.compat.XC_MethodHook;
import io.github.daqinshihuang.sesame.util.compat.XposedBridge;

/**
 * 接口凭证自动更新：宿主页面发出的请求头里往往带着平台凭证（如淘宝 3小时公益的 csr-token），
 * 模块既然已注入宿主，就可以在请求经过时把新凭证留下来，不需要 root 抓包工具、也不需要电脑。
 *
 * <p>通用设计：每种凭证只注册一个目标（页面域名 + 要取的请求头 + 保存动作），
 * 拦截、比对、写盘、日志全部复用。以后要支持别的凭证，在 {@link #TARGETS} 里加一条规格
 * 并在 {@link #apply} 里登记保存动作即可。
 *
 * <p>加强点：
 * <ul>
 *   <li>原生通道同时支持 {@code JSONObject} / {@code Map} / {@code JSONArray}（修复此前只认 Map
 *       导致 {@code CRVRequestProxy.handleRequest(Page, JSONObject, long)} 漏抓的问题）；</li>
 *   <li>覆盖 WebViewClient.shouldInterceptRequest、WebView.loadUrl extraHeaders、
 *       CRVRequestProxy.handleRequest、CRVNetworkProxy、H5NetworkManager.enqueue 五条只读通道；</li>
 *   <li>按 {@link CredentialPolicy} 做域名与凭证格式校验，脏值/半套凭证不覆盖有效凭证；</li>
 *   <li>写盘结果校验、失败保留待抓取状态、日志带通道与脱敏指纹；</li>
 *   <li>安装轻量 loadClass 观察，晚加载的目标类也能自动补挂，与抓包调试开关完全独立。</li>
 * </ul>
 */
public final class CredentialCapture {

    private static final String TAG = "CredentialCapture";

    /** 小程序 my.request 实际经过的原生网络代理；3 小时公益的凭证只在这条通道出现。 */
    private static final String CRV_REQUEST_PROXY = "com.alibaba.xriver.android.proxy.CRVRequestProxy";
    private static final String CRV_NETWORK_PROXY = "com.alibaba.xriver.android.proxy.CRVNetworkProxy";
    private static final String H5_NETWORK_MANAGER = "com.alipay.mobile.common.transport.h5.H5NetworkManager";
    private static final String ANDROID_WEBVIEW = "android.webkit.WebView";
    private static final String UC_WEBVIEW = "com.uc.webview.export.WebView";

    /** 一个凭证目标：host 命中且请求头里带齐 headers 时才采纳 */
    private static final class Target {
        final String id;
        final String label;
        final String host;
        final String[] headers;

        Target(String id, String label, String host, String... headers) {
            this.id = id;
            this.label = label;
            this.host = host;
            this.headers = headers;
        }
    }

    /** 采集到的 url + 请求头（只读解析，不改动宿主对象） */
    private static final class ParsedRequest {
        String url;
        final Map<String, String> headers = new HashMap<>();
    }

    private static final List<Target> TARGETS = new ArrayList<>();

    /** 需要动态补挂的宿主类 */
    private static final Set<String> TARGET_CLASSES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            ANDROID_WEBVIEW, UC_WEBVIEW, CRV_REQUEST_PROXY, CRV_NETWORK_PROXY, H5_NETWORK_MANAGER)));

    /** 各目标当天是否已提示过「待抓取」，避免每次失败都刷一条 */
    private static final Map<String, String> pendingDay = new ConcurrentHashMap<>();

    /** 已 hook 的 WebViewClient / 类，避免重复挂钩 */
    private static final Set<String> hookedKeys = ConcurrentHashMap.newKeySet();

    private static final AtomicBoolean installed = new AtomicBoolean();
    private static final AtomicBoolean enabledWarned = new AtomicBoolean();

    /** 防重入标记：避免反射/日志触发递归 hook 或 loadClass 回调 */
    private static final ThreadLocal<Boolean> IN_HOOK = new ThreadLocal<>();

    /** 更新统计与最近一次成功时间（用于日志观测与恢复提示） */
    private static volatile long lastUpdateMs;
    private static volatile long updateCount;
    private static volatile long expiredAtMs;

    static {
        TARGETS.add(new Target(CredentialPolicy.TARGET_3HOURS, CredentialPolicy.LABEL_3HOURS,
                CredentialPolicy.HOST_3HOURS, CredentialPolicy.HEADER_TOKEN, CredentialPolicy.HEADER_UUID));
    }

    private CredentialCapture() {
    }

    /**
     * 独立安装轻量拦截通道。
     * <p>不能挂在 MiniProgramCaptureHook 上：调试开关关闭时它整套都不安装，凭证功能会随之失效。
     * 这里只读目标请求头，不开 WebView 调试、不注入 JS，与完整抓包开关无关；
     * 同时安装 loadClass 观察，目标类晚于模块加载时也能自动补挂。
     */
    public static void install(ClassLoader classLoader) {
        if (classLoader == null) {
            return;
        }
        boolean winner = installed.compareAndSet(false, true);
        if (!winner) {
            return;
        }
        try {
            for (String name : TARGET_CLASSES) {
                Class<?> clazz = XHelpers.findClassIfExists(name, classLoader);
                if (clazz != null) {
                    onClassLoaded(clazz);
                }
            }
            installDeferredClassObserver(classLoader);
        } catch (Throwable t) {
            installed.set(false);
            Log.printStackTrace(TAG, t);
        }
    }

    /** 监听宿主类加载：仅对命中目标类的加载做补挂，不影响其它类加载性能 */
    private static void installDeferredClassObserver(ClassLoader classLoader) {
        try {
            XC_MethodHook callback = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (Boolean.TRUE.equals(IN_HOOK.get())) {
                        return;
                    }
                    Object result = param.getResult();
                    if (!(result instanceof Class)) {
                        return;
                    }
                    Class<?> clazz = (Class<?>) result;
                    if (TARGET_CLASSES.contains(clazz.getName())) {
                        IN_HOOK.set(Boolean.TRUE);
                        try {
                            onClassLoaded(clazz);
                        } catch (Throwable ignored) {
                        } finally {
                            IN_HOOK.remove();
                        }
                    }
                }
            };
            XposedBridge.hookAllMethods(ClassLoader.class, "loadClass", callback);
            try {
                Class<?> dexCl = XHelpers.findClassIfExists("dalvik.system.BaseDexClassLoader", classLoader);
                if (dexCl != null) {
                    XposedBridge.hookAllMethods(dexCl, "loadClass", callback);
                }
            } catch (Throwable ignored) {
            }
            Log.debug("凭证原生请求监听已就绪: loadClass 观察(" + TARGET_CLASSES.size() + " 类)");
        } catch (Throwable t) {
            Log.printStackTrace(TAG, t);
        }
    }

    /** 由 install / loadClass 观察调用：按类名补挂对应只读监听 */
    public static void onClassLoaded(Class<?> clazz) {
        if (clazz == null || !installed.get()) {
            return;
        }
        String name = clazz.getName();
        if (ANDROID_WEBVIEW.equals(name) || UC_WEBVIEW.equals(name)) {
            hookWebView(clazz);
        } else if (CRV_REQUEST_PROXY.equals(name)) {
            hookCrvRequestProxy(clazz);
        } else if (CRV_NETWORK_PROXY.equals(name)) {
            hookCrvNetworkProxy(clazz);
        } else if (H5_NETWORK_MANAGER.equals(name)) {
            hookH5NetworkManager(clazz);
        }
    }

    /** WebView：shouldInterceptRequest 请求头 + loadUrl extraHeaders 两条只读通道 */
    private static void hookWebView(Class<?> webViewClass) {
        if (!hookedKeys.add("WV:" + webViewClass.getName())) {
            return;
        }
        try {
            XposedBridge.hookAllMethods(webViewClass, "setWebViewClient", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam p) {
                    if (!isEnabled() || p.args == null || p.args.length == 0 || p.args[0] == null) {
                        return;
                    }
                    hookClient(p.args[0].getClass());
                }
            });
            XposedBridge.hookAllMethods(webViewClass, "loadUrl", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam p) {
                    if (!isEnabled() || p.args == null || p.args.length < 2 || !(p.args[1] instanceof Map)) {
                        return;
                    }
                    String url = p.args[0] == null ? "" : p.args[0].toString();
                    @SuppressWarnings("unchecked")
                    Map<String, String> headers = (Map<String, String>) p.args[1];
                    onRequest(url, headers, "loadUrl");
                }
            });
        } catch (Throwable t) {
            hookedKeys.remove("WV:" + webViewClass.getName());
            Log.printStackTrace(TAG, t);
        }
    }

    /** 只读 shouldInterceptRequest 的请求头，不改写返回值，业务链路不变 */
    private static void hookClient(Class<?> clientClass) {
        if (!hookedKeys.add("WVC:" + clientClass.getName())) {
            return;
        }
        try {
            XposedBridge.hookAllMethods(clientClass, "shouldInterceptRequest", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    if (!isEnabled() || p.args == null || p.args.length < 2) {
                        return;
                    }
                    try {
                        Object request = p.args[1];
                        // (WebView, String) 旧签名拿不到请求头，直接跳过
                        if (request == null || request instanceof String) {
                            return;
                        }
                        Object url = XHelpers.callMethod(request, "getUrl");
                        Object headers = XHelpers.callMethod(request, "getRequestHeaders");
                        if (url != null && headers instanceof Map) {
                            @SuppressWarnings("unchecked")
                            Map<String, String> map = (Map<String, String>) headers;
                            onRequest(url.toString(), map, "WebView");
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable t) {
            hookedKeys.remove("WVC:" + clientClass.getName());
            Log.printStackTrace(TAG, t);
        }
    }

    /**
     * 原生请求只读监听：handleRequest(Page, JSONObject, long)。
     * 修复此前只认 Map 导致 JSONObject 通道漏抓的问题，同时兼容 Map / JSONArray / Iterable 参数。
     */
    private static void hookCrvRequestProxy(Class<?> proxyClass) {
        if (!hookedKeys.add("CRV_REQ:" + proxyClass.getName())) {
            return;
        }
        try {
            int count = XposedBridge.hookAllMethods(proxyClass, "handleRequest", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam p) {
                    if (!isEnabled() || p.args == null) {
                        return;
                    }
                    ParsedRequest parsed = parseArgs(p.args, 0);
                    if (parsed.url != null && !parsed.url.isEmpty()) {
                        onRequest(parsed.url, parsed.headers, "CRVRequestProxy");
                    }
                }
            }).size();
            if (count > 0) {
                Log.debug("凭证原生请求监听已安装: CRVRequestProxy.handleRequest(" + count + ")");
            }
        } catch (Throwable t) {
            hookedKeys.remove("CRV_REQ:" + proxyClass.getName());
            Log.printStackTrace(TAG, t);
        }
    }

    /** XRiver 子进程网络代理：只读含 request/http 的方法参数 */
    private static void hookCrvNetworkProxy(Class<?> proxyClass) {
        if (!hookedKeys.add("CRV_NET:" + proxyClass.getName())) {
            return;
        }
        try {
            int count = 0;
            for (java.lang.reflect.Method m : proxyClass.getDeclaredMethods()) {
                String lower = m.getName().toLowerCase(java.util.Locale.ROOT);
                if (!lower.contains("request") && !lower.contains("http") && !lower.contains("fetch")) {
                    continue;
                }
                count += XposedBridge.hookAllMethods(proxyClass, m.getName(), new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam p) {
                        if (!isEnabled() || p.args == null) {
                            return;
                        }
                        ParsedRequest parsed = parseArgs(p.args, 0);
                        if (parsed.url != null && !parsed.url.isEmpty()) {
                            onRequest(parsed.url, parsed.headers, "CRVNetworkProxy");
                        }
                    }
                }).size();
            }
            if (count > 0) {
                Log.debug("凭证原生请求监听已安装: CRVNetworkProxy(" + count + ")");
            }
        } catch (Throwable t) {
            hookedKeys.remove("CRV_NET:" + proxyClass.getName());
            Log.printStackTrace(TAG, t);
        }
    }

    /** 支付宝原生 H5 传输层：enqueue 的请求对象带完整 url 与 getHeaders() */
    private static void hookH5NetworkManager(Class<?> managerClass) {
        if (!hookedKeys.add("H5_NET:" + managerClass.getName())) {
            return;
        }
        try {
            int count = XposedBridge.hookAllMethods(managerClass, "enqueue", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam p) {
                    if (!isEnabled() || p.args == null || p.args.length == 0 || p.args[0] == null) {
                        return;
                    }
                    Object req = p.args[0];
                    try {
                        Object url = XHelpers.callMethod(req, "getUrl");
                        Object headers = XHelpers.callMethod(req, "getHeaders");
                        if (url != null && headers != null) {
                            Map<String, String> map = new HashMap<>();
                            collectHeaders(headers, map, 0);
                            if (!map.isEmpty()) {
                                onRequest(url.toString(), map, "H5NetworkManager");
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }).size();
            if (count > 0) {
                Log.debug("凭证原生请求监听已安装: H5NetworkManager.enqueue(" + count + ")");
            }
        } catch (Throwable t) {
            hookedKeys.remove("H5_NET:" + managerClass.getName());
            Log.printStackTrace(TAG, t);
        }
    }

    /** 从多个参数中归并 url 与 headers（支持 JSONObject / Map / JSONArray / Iterable） */
    private static ParsedRequest parseArgs(Object[] args, int depth) {
        ParsedRequest out = new ParsedRequest();
        if (args == null || depth > 3) {
            return out;
        }
        for (Object arg : args) {
            collectFromObject(arg, out, depth);
        }
        return out;
    }

    private static void collectFromObject(Object raw, ParsedRequest out, int depth) {
        if (raw == null || depth > 3) {
            return;
        }
        if (raw instanceof Map) {
            Map<?, ?> map = (Map<?, ?>) raw;
            Object url = map.get("url");
            if (url != null && out.url == null) {
                out.url = url.toString();
            }
            // 嵌套的 headers 字段（Map / 数组）必须递归收集，不能只扫顶层键
            Object nested = map.get("headers");
            if (nested != null) {
                collectHeaders(nested, out.headers, depth + 1);
            }
            collectHeaders(map, out.headers, depth + 1);
            return;
        }
        if (raw instanceof JSONObject) {
            JSONObject jo = (JSONObject) raw;
            String url = jo.optString("url", "");
            if (!url.isEmpty() && out.url == null) {
                out.url = url;
            }
            if (jo.has("headers")) {
                collectHeaders(jo.opt("headers"), out.headers, depth + 1);
            }
            collectHeaders(jo, out.headers, depth + 1);
            return;
        }
        if (raw instanceof JSONArray) {
            JSONArray arr = (JSONArray) raw;
            for (int i = 0; i < arr.length(); i++) {
                collectFromObject(arr.opt(i), out, depth + 1);
            }
            return;
        }
        if (raw instanceof Iterable) {
            for (Object item : (Iterable<?>) raw) {
                collectFromObject(item, out, depth + 1);
            }
        }
    }

    /**
     * 宿主 headers 常见结构：{名称:值} 的 Map/JSONObject，或 [{名称:值}, ...] /
     * [{"name":...,"value":...}, ...] 的数组。不认识的键跳过，不污染请求头集合。
     */
    private static void collectHeaders(Object raw, Map<String, String> output, int depth) {
        if (raw == null || depth > 4) {
            return;
        }
        if (raw instanceof Map) {
            Map<?, ?> map = (Map<?, ?>) raw;
            Object name = map.get("name");
            if (name != null && map.containsKey("value")) {
                addHeader(output, name, map.get("value"));
                return;
            }
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String key = entry.getKey() == null ? "" : entry.getKey().toString();
                if ("url".equalsIgnoreCase(key) || "headers".equalsIgnoreCase(key)
                        || "data".equalsIgnoreCase(key) || "params".equalsIgnoreCase(key)) {
                    continue;
                }
                addHeader(output, entry.getKey(), entry.getValue());
            }
        } else if (raw instanceof JSONObject) {
            JSONObject jo = (JSONObject) raw;
            if (jo.has("name") && jo.has("value")) {
                addHeader(output, jo.opt("name"), jo.opt("value"));
                return;
            }
            java.util.Iterator<String> keys = jo.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                if ("url".equalsIgnoreCase(key) || "headers".equalsIgnoreCase(key)
                        || "data".equalsIgnoreCase(key) || "params".equalsIgnoreCase(key)) {
                    continue;
                }
                addHeader(output, key, jo.opt(key));
            }
        } else if (raw instanceof JSONArray) {
            JSONArray arr = (JSONArray) raw;
            for (int i = 0; i < arr.length(); i++) {
                collectHeaders(arr.opt(i), output, depth + 1);
            }
        } else if (raw instanceof Iterable) {
            for (Object item : (Iterable<?>) raw) {
                collectHeaders(item, output, depth + 1);
            }
        }
    }

    private static void addHeader(Map<String, String> output, Object name, Object value) {
        if (name != null && value != null && !(value instanceof Map)
                && !(value instanceof Iterable) && !(value instanceof JSONObject) && !(value instanceof JSONArray)) {
            output.put(name.toString(), value.toString());
        }
    }

    /** 总开关：默认开启，关闭后完全不读取任何请求头 */
    public static boolean isEnabled() {
        try {
            return Boolean.TRUE.equals(BaseModel.getAutoCredentialUpdate().getValue());
        } catch (Throwable t) {
            if (enabledWarned.compareAndSet(false, true)) {
                Log.err(TAG, "自动更新接口凭证开关读取失败，暂按关闭处理");
            }
            return false;
        }
    }

    /**
     * 请求经过时的入口（只读，不影响请求本身）。
     *
     * @param url     请求地址
     * @param headers 请求头，可能为 null
     */
    public static void onRequest(String url, Map<String, String> headers) {
        onRequest(url, headers, "WebView");
    }

    /** 带通道名的入口，便于日志定位是哪个宿主通道抓到的凭证 */
    public static void onRequest(String url, Map<String, String> headers, String channel) {
        if (url == null || headers == null || headers.isEmpty() || !isEnabled()) {
            return;
        }
        try {
            for (Target target : TARGETS) {
                if (!CredentialPolicy.isHostMatch(url, target.host)) {
                    continue;
                }
                List<String> values = new ArrayList<>(target.headers.length);
                for (String name : target.headers) {
                    String value = CredentialPolicy.header(headers, name);
                    if (!CredentialPolicy.isValidValue(name, value)) {
                        // 头不齐或格式不合法不采纳，避免把半套/脏凭证写进去
                        values.clear();
                        break;
                    }
                    values.add(value);
                }
                boolean pairValid = values.size() < 2 || CredentialPolicy.isValidPair(values.get(0), values.get(1));
                if (!values.isEmpty() && pairValid) {
                    apply(target, values, channel == null ? "unknown" : channel);
                }
                return;
            }
        } catch (Throwable t) {
            Log.printStackTrace(TAG, t);
        }
    }

    /** 与现值不同才写盘，并记一条带通道与脱敏指纹的明确结论 */
    private static void apply(Target target, List<String> values, String channel) {
        if (!CredentialPolicy.TARGET_3HOURS.equals(target.id)) {
            return;
        }
        TokenConfig config = TokenConfig.INSTANCE;
        String newToken = values.get(0);
        String newUuid = values.get(1);
        boolean tokenChanged = !newToken.equals(config.getThreeHoursCsrToken());
        boolean uuidChanged = !newUuid.equals(config.getThreeHoursCsrUuid());
        if (!tokenChanged && !uuidChanged) {
            return;
        }
        String prevToken = config.getThreeHoursCsrToken();
        config.setThreeHoursCsrToken(newToken);
        config.setThreeHoursCsrUuid(newUuid);
        boolean saved = WriteResultPolicy.isSaved(Boolean.TRUE.equals(TokenConfig.save()));
        if (!saved) {
            // 写盘失败：保留 pendingDay/expiredAtMs，下次请求继续尝试
            Log.err(TAG, CredentialPolicy.failedSaveText(target.label));
            return;
        }
        boolean wasExpired = expiredAtMs > 0L;
        pendingDay.remove(target.id);
        expiredAtMs = 0L;
        lastUpdateMs = System.currentTimeMillis();
        updateCount++;
        Log.record(CredentialPolicy.updatedText(target.label, channel, newToken, newUuid, true));
        if (wasExpired) {
            Log.record(CredentialPolicy.restoredText(target.label));
        }
        // 若 uuid 变了但 token 未变，也说明凭证整体已刷新，避免 prevToken 未使用告警
        if (!tokenChanged && !prevToken.isEmpty()) {
            Log.debug("凭证仅 csr-uuid 更新");
        }
    }

    /** 接口报凭证失效时调用：登记待抓取，当天只提示一次 */
    public static void markExpired(String targetId) {
        String today = TimeUtil.getDateStr();
        if (CredentialPolicy.alreadyPromptedToday(today, pendingDay.put(targetId, today))) {
            return;
        }
        expiredAtMs = System.currentTimeMillis();
        for (Target target : TARGETS) {
            if (target.id.equals(targetId)) {
                Log.record(CredentialPolicy.expiredText(target.label));
                return;
            }
        }
    }

    /** 最近一次成功更新时间（毫秒），0 表示本进程尚未抓到过 */
    public static long getLastUpdateMs() {
        return lastUpdateMs;
    }

    /** 本进程累计成功更新次数 */
    public static long getUpdateCount() {
        return updateCount;
    }
}
