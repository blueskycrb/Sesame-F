package io.github.daqinshihuang.sesame.ui.settings;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;

/**
 * 好友统计页对外跳转（进入好友主页 / 好友森林）的策略。
 *
 * <p>进入好友主页需要先写「待打开标记」再拉起支付宝进程，基线忽略了
 * {@code FileUtil.write2File()} 的返回值，写盘失败仍照样拉起支付宝，宿主 resume 后读不到标记，
 * 用户看到的就是「点了没反应」；拉起 intent 为空或抛异常时也只写日志、没有任何提示。
 * 进入好友森林的深链在页面里手拼、异常也只写日志。这里把标记内容、深链拼装与失败提示收口为纯逻辑。
 */
public final class FriendJumpPolicy {

    /** 好友 ID 为空时的提示。 */
    public static final String EMPTY_USER_ID_TEXT = "好友ID为空，无法打开";
    /** 待打开标记写入失败提示。 */
    public static final String PROFILE_WRITE_FAILED_TEXT = "无法写入待打开好友标记，请检查存储空间";
    /** 未找到支付宝时的提示。 */
    public static final String PROFILE_NO_HOST_TEXT = "未找到支付宝，无法打开好友主页";
    /** 拉起支付宝发生异常时的提示。 */
    public static final String PROFILE_LAUNCH_FAILED_TEXT = "打开好友主页失败，请稍后重试";
    /** 打开好友森林失败提示。 */
    public static final String FOREST_OPEN_FAILED_TEXT = "无法打开好友森林，请确认支付宝已安装";

    /** 好友森林 H5 主页地址前缀。 */
    private static final String FOREST_H5_PREFIX =
            "https://60000002.h5app.alipay.com/www/home.html?userId=";
    /** 支付宝 H5 容器 scheme 前缀。 */
    private static final String FOREST_SCHEME_PREFIX =
            "alipays://platformapi/startapp?saId=10000007&qrcode=";

    private FriendJumpPolicy() {
    }

    /** 好友 ID 是否有效（去空白后非空）。 */
    public static boolean isUserIdValid(String userId) {
        return userId != null && !userId.trim().isEmpty();
    }

    /** 好友 ID 为空时的提示。 */
    public static String emptyUserIdText() {
        return EMPTY_USER_ID_TEXT;
    }

    /** 待打开好友标记内容：第一行好友 ID，第二行写入时间戳。 */
    public static String pendingProfileContent(String userId, long nowMillis) {
        return userId + "\n" + nowMillis;
    }

    /** 待打开标记写入失败的提示。 */
    public static String profileWriteFailedText() {
        return PROFILE_WRITE_FAILED_TEXT;
    }

    /** 未找到支付宝的提示。 */
    public static String profileNoHostText() {
        return PROFILE_NO_HOST_TEXT;
    }

    /** 拉起支付宝异常的提示。 */
    public static String profileLaunchFailedText() {
        return PROFILE_LAUNCH_FAILED_TEXT;
    }

    /** 打开好友森林失败的提示。 */
    public static String forestOpenFailedText() {
        return FOREST_OPEN_FAILED_TEXT;
    }

    /**
     * 生成支付宝森林 H5 好友主页的深链：
     * {@code alipays://platformapi/startapp?saId=10000007&qrcode=<urlEncode(https://...?userId=<urlEncode(id)>)>}。
     */
    public static String forestDeepLink(String userId) throws UnsupportedEncodingException {
        String uid = URLEncoder.encode(userId, "UTF-8");
        return FOREST_SCHEME_PREFIX + URLEncoder.encode(FOREST_H5_PREFIX + uid, "UTF-8");
    }
}
