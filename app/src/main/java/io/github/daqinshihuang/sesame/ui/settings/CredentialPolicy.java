package io.github.daqinshihuang.sesame.ui.settings;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 自动更新接口凭证的统一策略（纯 JDK 可测）。
 *
 * <p>此前凭证采集存在四类问题：
 * <ol>
 *   <li>原生请求通道只识别 {@code Map}，而小程序 {@code CRVRequestProxy.handleRequest(Page, JSONObject, long)}
 *       实际传的是 {@code JSONObject}，导致这条最关键的通道抓不到凭证；</li>
 *   <li>只监听 WebViewClient.shouldInterceptRequest 与 CRVRequestProxy，漏掉 WebView.loadUrl 的
 *       extraHeaders、CRVNetworkProxy、支付宝原生 H5 传输层等常见凭证来源；</li>
 *   <li>只要请求头非空就采纳，缺少格式校验，脏值/半套凭证可能覆盖已存的有效凭证；</li>
 *   <li>写盘结果未校验、日志无脱敏指纹与通道信息，抓没抓到难以定位。</li>
 * </ol>
 *
 * <p>本策略集中目标规格、URL 命中、请求头查找、凭证格式校验、脱敏留痕与新鲜度判定，
 * 新增凭证目标只需在 {@code CredentialCapture} 的 {@code TARGETS} 里追加一条规格并登记保存动作。
 */
public final class CredentialPolicy {

    private CredentialPolicy() {
    }

    /** 3 小时公益：页面域名与两个必需请求头 */
    public static final String TARGET_3HOURS = "3hours";
    public static final String LABEL_3HOURS = "3小时公益";
    public static final String HOST_3HOURS = "m.3hours.taobao.com";
    public static final String HEADER_TOKEN = "csr-token";
    public static final String HEADER_UUID = "csr-uuid";

    /** UUID 形态凭证（csr-token / csr-uuid 均为标准 UUID） */
    private static final Pattern UUID = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");
    /** 通用凭证：可见 ASCII，无空白/控制字符 */
    private static final Pattern GENERIC = Pattern.compile("^[!-~]{8,256}$");
    /** URL 白名单前缀 */
    private static final String[] URL_SCHEMES = { "https://", "http://" };

    /** 凭证新鲜度参考时长（24 小时）：超过后若再次触发失效提示，可给出更明确的引导 */
    public static final long FRESH_WINDOW_MS = 24L * 60L * 60L * 1000L;
    private static final int MASK_KEEP = 4;

    /**
     * URL 是否命中目标域名（大小写不敏感且必须带 http/https 协议）。
     * 只比对 authority（协议后到第一个 / ? # 之间），避免 query/path 中伪造的域名造成误采纳。
     */
    public static boolean isHostMatch(String url, String host) {
        if (url == null || host == null || host.isEmpty()) {
            return false;
        }
        String lower = url.toLowerCase(Locale.ROOT);
        int start = -1;
        for (String scheme : URL_SCHEMES) {
            if (lower.startsWith(scheme)) {
                start = scheme.length();
                break;
            }
        }
        if (start < 0) {
            return false;
        }
        int end = lower.length();
        for (int i = start; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (c == '/' || c == '?' || c == '#') {
                end = i;
                break;
            }
        }
        String authority = lower.substring(start, end);
        int at = authority.lastIndexOf('@');
        if (at >= 0) {
            authority = authority.substring(at + 1);
        }
        int colon = authority.indexOf(':');
        if (colon >= 0) {
            authority = authority.substring(0, colon);
        }
        String target = host.toLowerCase(Locale.ROOT);
        return authority.equals(target) || authority.endsWith("." + target);
    }

    /** 请求头名不区分大小写查找 */
    public static String header(Map<String, String> headers, String name) {
        if (headers == null || name == null) {
            return null;
        }
        String exact = headers.get(name);
        if (exact != null) {
            return exact;
        }
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(name)) {
                return entry.getValue();
            }
        }
        return null;
    }

    /**
     * 凭证格式校验：csr-token 与 csr-uuid 必须是标准 UUID；其它凭证要求 8~256 位可见 ASCII。
     * 拒绝 null / undefined / 含空白或控制字符的脏值，避免覆盖已存有效凭证。
     */
    public static boolean isValidValue(String headerName, String value) {
        if (value == null || value.isEmpty()) {
            return false;
        }
        String lower = headerName == null ? "" : headerName.toLowerCase(Locale.ROOT);
        if (HEADER_TOKEN.equals(lower) || HEADER_UUID.equals(lower)) {
            return UUID.matcher(value).matches();
        }
        if ("null".equalsIgnoreCase(value) || "undefined".equalsIgnoreCase(value)) {
            return false;
        }
        return GENERIC.matcher(value).matches();
    }

    /** 判断一组凭证是否全部合法且互不相同（csr-token 与 csr-uuid 不应为同一串） */
    public static boolean isValidPair(String token, String uuid) {
        return isValidValue(HEADER_TOKEN, token)
                && isValidValue(HEADER_UUID, uuid)
                && !token.equals(uuid);
    }

    /** 脱敏指纹：保留首尾 4 位 + 长度，便于核对是否更新而不落完整凭证 */
    public static String mask(String value) {
        if (value == null || value.isEmpty()) {
            return "(空)";
        }
        int len = value.length();
        if (len <= MASK_KEEP * 2) {
            return "***(len=" + len + ")";
        }
        return value.substring(0, MASK_KEEP) + "..." + value.substring(len - MASK_KEEP)
                + "(len=" + len + ")";
    }

    /** 凭证是否仍在新鲜窗口内 */
    public static boolean isFresh(long lastUpdateMs, long nowMs) {
        return lastUpdateMs > 0L && nowMs - lastUpdateMs <= FRESH_WINDOW_MS;
    }

    /** 当天是否已提示过「待抓取」，避免每次失败刷屏 */
    public static boolean alreadyPromptedToday(String today, String cachedDay) {
        return today != null && today.equals(cachedDay);
    }

    /** 更新成功日志文案（带通道与脱敏指纹） */
    public static String updatedText(String label, String channel, String token, String uuid, boolean saved) {
        return "凭证🔄" + label + "已自动更新[" + channel + "]"
                + " csr-token=" + mask(token) + " csr-uuid=" + mask(uuid)
                + (saved ? "（已落盘）" : "（落盘失败，待重试）");
    }

    /** 凭证失效提示文案 */
    public static String expiredText(String label) {
        return "凭证⚠️" + label + "凭证失效，打开一次" + label + "页面即可自动更新（无需抓包工具）";
    }

    /** 写盘失败留痕文案 */
    public static String failedSaveText(String label) {
        return "凭证❌" + label + "写盘失败，已保留待抓取状态以便下次重试";
    }

    /** 采纳到有效凭证后的恢复提示 */
    public static String restoredText(String label) {
        return "凭证✅" + label + "凭证已恢复有效";
    }
}
