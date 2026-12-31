package io.github.daqinshihuang.sesame.ui.settings;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 抓包功能统一策略（纯 JDK，可独立单测）。
 *
 * <p>此前开关判定、URL 黑白名单、JS 注入脚本、敏感头处理、请求配对与 JSON 递归分散在
 * {@code MiniProgramCaptureHook}、{@code Log.capture}、{@code ApplicationHook} 三处，
 * 其中 Java 与 JS 两份黑名单手工同步、安装失败日志重复打印、请求配对无超时、深 JSON 递归无上限、
 * 凭证明文直接落进抓包日志。本策略类把这些判定收敛为单一数据源与可测试入口：
 *
 * <ul>
 *   <li>{@link #enabled(boolean, boolean, boolean)}：抓包总开关唯一判定</li>
 *   <li>{@link #BLACKLIST_HOSTS} / {@link #STATIC_SUFFIXES}：Java 与注入 JS 共用的过滤清单</li>
 *   <li>{@link #jsNetHook()}：按上述清单动态生成 JS 抓包脚本（含 sendBeacon）</li>
 *   <li>{@link #maskSensitiveHeader(String, String)}：凭证类请求头脱敏留痕</li>
 *   <li>{@link #PENDING_TTL_MS}：请求/响应配对超时，防止残留队列污染后续配对</li>
 *   <li>{@link #RateLimiter}：抓包记录速率与总量限流，避免高频请求刷爆日志</li>
 *   <li>{@link #MAX_JSON_DEPTH} / {@link #MAX_JSON_NODES}：深层嵌套 JSON 解析防护</li>
 * </ul>
 */
public final class CapturePolicy {

    private CapturePolicy() {
    }

    /** 与抓包相关的非业务域名（埋点、日志、CDN 等），Java/JS 共用 */
    public static final String[] BLACKLIST_HOSTS = {
            "hybrid.alipay-eco.com", "xxl-log", "mmstat", "amdc.", "arms",
            "alicdn.com", "tbcdn.cn", "alipayobjects.com", "gtimg.cn",
            "mdap.", "loggw", "mgs-gw", "alog.", "umeng.com", "amap.com"
    };

    /** 静态资源后缀，Java/JS 共用 */
    public static final String[] STATIC_SUFFIXES = {
            ".js", ".css", ".png", ".jpg", ".jpeg", ".gif", ".webp", ".ico",
            ".svg", ".woff", ".woff2", ".ttf", ".html", ".htm", ".mp4", ".mp3",
            ".wasm", ".ogg", ".wav", ".aac", ".m4a", ".atlas", ".skel", ".fnt",
            ".ktx", ".pvr", ".unityweb"
    };

    /** 单条抓包记录最大长度 */
    public static final int MAX_LOG_LEN = 200000;
    /** 单个请求/响应体最大抓取长度 */
    public static final int MAX_BODY_CAPTURE = 65536;
    /** 同一 URL 待配对请求队列上限 */
    public static final int MAX_PENDING_PER_URL = 8;
    /** 待配对请求有效期（毫秒），超时即丢弃，避免无响应请求污染后续配对 */
    public static final long PENDING_TTL_MS = 60_000L;
    /** 深层 JSON 解析最大递归深度 */
    public static final int MAX_JSON_DEPTH = 10;
    /** 深层 JSON 解析最大节点数 */
    public static final int MAX_JSON_NODES = 4000;
    /** 每秒最多写入的抓包记录数 */
    public static final int MAX_RECORDS_PER_SEC = 120;
    /** 单进程累计最多写入的抓包记录数 */
    public static final int MAX_RECORDS_TOTAL = 20000;
    /** 敏感头脱敏后保留的前缀/后缀长度 */
    private static final int MASK_KEEP = 4;

    private static final String[] SENSITIVE_HEADERS = {
            "csr-token", "csr-uuid", "authorization", "cookie", "set-cookie",
            "x-token", "token", "signature", "sign", "session", "password", "passwd"
    };

    /** 抓包总开关唯一判定：PC 调试开关，或「小程序抓包 + 手动会话」同时开启 */
    public static boolean enabled(boolean enableDebugLog, boolean gameAutoCapture, boolean gameCaptureActive) {
        return enableDebugLog || (gameAutoCapture && gameCaptureActive);
    }

    /**
     * 是否为「小程序抓包会话」：小程序抓包总开关与手动会话同时开启才算。
     * <p>注入 H5 脚本、监听全进程类加载这两类侵入性动作只允许在会话内做：
     * PC「抓包记录」只需要记录 MTOP/RPC，不该让宿主每打开一个 H5 页面
     * （蚂蚁森林、各类活动页）都背上脚本劫持和 loadClass hook 的开销。
     */
    public static boolean session(boolean gameAutoCapture, boolean gameCaptureActive) {
        return gameAutoCapture && gameCaptureActive;
    }

    /** 待配对请求是否已过期 */
    public static boolean isPendingExpired(long enqueuedAtMs, long nowMs) {
        return enqueuedAtMs <= 0L || nowMs - enqueuedAtMs > PENDING_TTL_MS;
    }

    /** 深层 JSON 解析是否仍在深度与节点预算内 */
    public static boolean canParseJson(int depth, int nodes) {
        return depth <= MAX_JSON_DEPTH && nodes <= MAX_JSON_NODES;
    }

    /** 是否为可抓取的 http/https 请求 */
    public static boolean isHttpUrl(String url) {
        if (url == null || url.length() < 8) {
            return false;
        }
        String lower = url.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return false;
        }
        return !isBlacklistedOrStatic(lower);
    }

    /** 是否为可抓取的 ws/wss 请求 */
    public static boolean isWsUrl(String url) {
        if (url == null || url.length() < 6) {
            return false;
        }
        String lower = url.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("ws://") && !lower.startsWith("wss://")) {
            return false;
        }
        for (String host : BLACKLIST_HOSTS) {
            if (lower.contains(host)) {
                return false;
            }
        }
        return true;
    }

    /** 是否为任意可抓包 URL */
    public static boolean isAnyUrl(String url) {
        return isHttpUrl(url) || isWsUrl(url);
    }

    private static boolean isBlacklistedOrStatic(String lower) {
        for (String host : BLACKLIST_HOSTS) {
            if (lower.contains(host)) {
                return true;
            }
        }
        int query = lower.indexOf('?');
        String path = query >= 0 ? lower.substring(0, query) : lower;
        int slash = path.indexOf('/', 8);
        if (slash >= 0) {
            path = path.substring(slash);
        }
        for (String suffix : STATIC_SUFFIXES) {
            if (path.endsWith(suffix)) {
                return true;
            }
        }
        return false;
    }

    /** 请求头名是否为凭证/会话等敏感头 */
    public static boolean isSensitiveHeader(String name) {
        if (name == null || name.isEmpty()) {
            return false;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        for (String key : SENSITIVE_HEADERS) {
            if (lower.equals(key) || lower.contains(key)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 敏感头脱敏：保留首尾少量字符与长度，既便于核对凭证是否更新，又不把完整凭证明文写进抓包日志。
     * 非敏感头原样返回。
     */
    public static String maskSensitiveHeader(String name, String value) {
        if (value == null) {
            return "";
        }
        if (!isSensitiveHeader(name)) {
            return value;
        }
        int len = value.length();
        if (len <= MASK_KEEP * 2) {
            return "***(len=" + len + ")";
        }
        return value.substring(0, MASK_KEEP) + "..." + value.substring(len - MASK_KEEP)
                + "(len=" + len + ")";
    }

    /** 单条抓包记录的统一裁剪 */
    public static String clipRecord(String s) {
        if (s == null) {
            return "";
        }
        return s.length() > MAX_LOG_LEN ? s.substring(0, MAX_LOG_LEN) + "...(truncated)" : s;
    }

    /** 安装失败单行留痕文案（替代重复日志） */
    public static String installFailureText(String name, String reason) {
        return "增强抓包hook安装失败[" + name + "]: " + (reason == null ? "unknown" : reason);
    }

    /** 抓包安装/复位汇总文案 */
    public static String installSummaryText(int okChannels, int failedChannels) {
        return "增强抓包hook汇总: 成功=" + okChannels + " 失败=" + failedChannels;
    }

    /** 生成 JS 数组字面量，供注入脚本使用 */
    private static String jsArray(String[] items) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < items.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append('"').append(items[i].replace("\\", "\\\\").replace("\"", "\\\"")).append('"');
        }
        return sb.append(']').toString();
    }

    /**
     * 按 Java 侧同一份过滤清单动态生成 WebView 抓包脚本，只读记录 fetch/XHR/WebSocket/sendBeacon。
     * 黑名单与静态后缀不再在 JS 中维护第二份，避免两端不同步。
     */
    public static String jsNetHook() {
        return "(function(){try{"
                + "if(window.__sesameNetHooked)return;window.__sesameNetHooked=true;"
                + "var SKIP_H=" + jsArray(BLACKLIST_HOSTS) + ";"
                + "var SKIP_E=" + jsArray(STATIC_SUFFIXES) + ";"
                + "function ok(u){if(!u)return false;var l=String(u).toLowerCase();"
                + "if(!(l.indexOf('http://')===0||l.indexOf('https://')===0||l.indexOf('ws://')===0||l.indexOf('wss://')===0))return false;"
                + "for(var i=0;i<SKIP_H.length;i++){if(l.indexOf(SKIP_H[i])>=0)return false;}"
                + "var p=l.split('?')[0];for(var j=0;j<SKIP_E.length;j++){if(p.slice(-SKIP_E[j].length)===SKIP_E[j])return false;}return true;}"
                + "function cut(s){if(s==null)return '';if(typeof s!=='string'){try{s=JSON.stringify(s);}catch(e){s=String(s);}}return s.length>8000?s.slice(0,8000)+'...(cut)':s;}"
                + "function emit(t,m,u,req,res){try{if(!ok(u))return;console.debug('__SESAME_NET__'+JSON.stringify({t:t,m:m,u:String(u),q:cut(req),r:cut(res)}));}catch(e){}}" +
                "if(window.fetch){var _f=window.fetch;window.fetch=function(input,init){"
                + "var u=typeof input==='string'?input:(input&&input.url)||'';"
                + "var m=(init&&init.method)||(input&&input.method)||'GET';"
                + "var b=(init&&init.body)||'';var p=_f.apply(this,arguments);"
                + "if(ok(u)){p.then(function(resp){try{resp.clone().text().then(function(txt){emit('JS_FETCH',m,u,b,txt);}).catch(function(){});}catch(e){}}).catch(function(){});}"
                + "return p;};}"
                + "if(window.XMLHttpRequest){var _o=XMLHttpRequest.prototype.open,_s=XMLHttpRequest.prototype.send;"
                + "XMLHttpRequest.prototype.open=function(m,u){this.__sm_m=m;this.__sm_u=u;return _o.apply(this,arguments);};"
                + "XMLHttpRequest.prototype.send=function(b){var x=this,u=x.__sm_u,m=x.__sm_m||'GET';"
                + "if(ok(u)){x.addEventListener('load',function(){try{var rt=(!x.responseType||x.responseType==='text')?x.responseText:(x.responseType==='json'?x.response:'['+x.responseType+']');emit('JS_XHR',m,u,b,rt);}catch(e){}});}"
                + "return _s.apply(this,arguments);};}"
                + "if(navigator.sendBeacon){var _b=navigator.sendBeacon;navigator.sendBeacon=function(u,d){"
                + "try{emit('JS_BEACON','POST',u,d,'');}catch(e){}return _b.apply(this,arguments);};}"
                + "if(window.WebSocket){var _WS=window.WebSocket;window.WebSocket=function(u,pr){"
                + "var ws=pr!==undefined?new _WS(u,pr):new _WS(u);"
                + "if(ok(u)){emit('JS_WS_OPEN','WS',u,'','');var _sd=ws.send;ws.send=function(d){try{emit('JS_WS_SEND','WS',u,(typeof d==='string')?d:'[binary len='+(d&&d.byteLength||0)+']','');}catch(e){}return _sd.apply(this,arguments);};"
                + "ws.addEventListener('message',function(ev){try{var d=ev.data;emit('JS_WS_RECV','WS',u,'',(typeof d==='string')?d:'[binary len='+(d&&d.byteLength||0)+']');}catch(e){}});}"
                + "return ws;};window.WebSocket.prototype=_WS.prototype;window.WebSocket.CONNECTING=_WS.CONNECTING;window.WebSocket.OPEN=_WS.OPEN;window.WebSocket.CLOSING=_WS.CLOSING;window.WebSocket.CLOSED=_WS.CLOSED;}"
                + "}catch(e){}})();";
    }

    /** 抓包记录节流器：按秒限流 + 单进程累计上限，防止高频请求刷爆调试日志 */
    public static final class RateLimiter {
        private final AtomicInteger secCount = new AtomicInteger();
        private final AtomicLong secStamp = new AtomicLong();
        private final AtomicLong total = new AtomicLong();
        private final int perSec;
        private final long maxTotal;

        public RateLimiter(int perSec, long maxTotal) {
            this.perSec = perSec;
            this.maxTotal = maxTotal;
        }

        public boolean tryAcquire(long nowMs) {
            if (total.get() >= maxTotal) {
                return false;
            }
            long stamp = secStamp.get();
            if (nowMs - stamp >= 1000L || stamp <= 0L) {
                if (secStamp.compareAndSet(stamp, nowMs)) {
                    secCount.set(0);
                }
            }
            if (secCount.incrementAndGet() > perSec) {
                return false;
            }
            total.incrementAndGet();
            return true;
        }

        public long totalAcquired() {
            return total.get();
        }
    }
}
