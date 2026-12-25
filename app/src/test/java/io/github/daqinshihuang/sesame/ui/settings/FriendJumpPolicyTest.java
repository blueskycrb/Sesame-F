package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FriendJumpPolicyTest {

    @Test
    public void userIdValidation() {
        assertFalse(FriendJumpPolicy.isUserIdValid(null));
        assertFalse(FriendJumpPolicy.isUserIdValid(""));
        assertFalse(FriendJumpPolicy.isUserIdValid("  \t "));
        assertTrue(FriendJumpPolicy.isUserIdValid("2088001122334455"));
        assertTrue(FriendJumpPolicy.isUserIdValid(" 2088001122334455 "));
        assertEquals("好友ID为空，无法打开", FriendJumpPolicy.emptyUserIdText());
    }

    @Test
    public void pendingProfileContentFormat() {
        assertEquals("2088001122334455\n1700000000000",
                FriendJumpPolicy.pendingProfileContent("2088001122334455", 1700000000000L));
        String[] lines = FriendJumpPolicy.pendingProfileContent("abc", 0L).split("\n");
        assertEquals(2, lines.length);
        assertEquals("abc", lines[0]);
        assertEquals("0", lines[1]);
    }

    @Test
    public void forestDeepLinkEncodesBothLayers() throws Exception {
        String url = FriendJumpPolicy.forestDeepLink("2088001122334455");
        assertEquals("alipays://platformapi/startapp?saId=10000007&qrcode="
                + "https%3A%2F%2F60000002.h5app.alipay.com%2Fwww%2Fhome.html%3FuserId%3D2088001122334455",
                url);
    }

    @Test
    public void forestDeepLinkEncodesSpecialCharacters() throws Exception {
        String url = FriendJumpPolicy.forestDeepLink("a b&c=1");
        assertTrue(url.startsWith("alipays://platformapi/startapp?saId=10000007&qrcode="));
        assertFalse(url.contains(" "));
        assertFalse(url.contains("&c=1"));
        assertTrue(url.contains("a%2Bb%2526c%253D1"));
    }

    @Test
    public void failureTexts() {
        assertEquals("无法写入待打开好友标记，请检查存储空间", FriendJumpPolicy.profileWriteFailedText());
        assertEquals("未找到支付宝，无法打开好友主页", FriendJumpPolicy.profileNoHostText());
        assertEquals("打开好友主页失败，请稍后重试", FriendJumpPolicy.profileLaunchFailedText());
        assertEquals("无法打开好友森林，请确认支付宝已安装", FriendJumpPolicy.forestOpenFailedText());
    }
}
