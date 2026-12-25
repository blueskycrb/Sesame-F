package io.github.daqinshihuang.sesame.util.log;

import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class LogNoisePolicyTest {

    /** 基线实现（逐字拷贝 Log.isRecordNoise 的判定链），用于等价性对照。 */
    private static boolean legacy(String s) {
        if (s == null || s.isEmpty()) return true;
        if (s.length() > 400 || s.indexOf('\n') >= 0) return true;
        char c0 = s.charAt(0);
        boolean maybeTech = c0 == '[' || (c0 >= 'A' && c0 <= 'Z') || (c0 >= 'a' && c0 <= 'z');
        if (maybeTech && java.util.regex.Pattern.compile(
                "^(\\[[^\\]]{0,16}\\])?[A-Za-z][A-Za-z0-9_$.]{1,32}(, |: |:|：| |[\\u4e00-\\u9fa5])").matcher(s).find()) {
            return true;
        }
        return s.contains("http://") || s.contains("https://") || s.contains("alipays://")
                || s.contains("-> {") || s.contains("响应=") || s.contains("返回 code=")
                || s.contains("error:") || s.contains("Error:")
                || s.contains("MtopUtil") || s.contains("MtopService")
                || s.contains("MtopTrace") || s.contains("HttpTrace") || s.contains("观察点")
                || s.contains("已挂载") || s.contains("dry-run") || s.contains("dry\u2011run")
                || s.contains("mk1") || s.contains("CaptchaDialogUtil") || s.contains("rdsCaptchaHandle")
                || s.contains("Hook") || s.contains("BinderProxy") || s.contains("间隔限制")
                || s.contains("设置定时唤醒") || s.contains("capture hooks")
                || s.contains("loadClass") || s.contains("ClassLoader") || s.contains("Registering handler")
                || s.contains("过滑块") || s.contains("{\"") || s.contains("| method:")
                || s.contains("rpc response") || s.contains("服务器时间") || s.contains("能量成熟时间")
                || s.contains("收取耗时") || s.contains("🔍探测") || s.contains("subjectAltNames")
                || s.contains("Content-Type:") || s.contains("Set-Cookie")
                || s.contains("查询进度") || s.contains("抽奖[第") || s.contains("保护罩查询")
                || s.contains("刷新进度[") || s.contains("广播") || s.contains("broadcast")
                || s.contains("Broadcast") || s.contains("intent:Intent") || s.contains("Intent {")
                || s.contains("Activity 显示") || s.contains("send active status")
                || s.contains("🔬") || s.contains("🕶️") || s.contains("🫥")
                || s.contains("注入脚本") || s.contains("注入页面") || s.contains("探针")
                || s.contains("点击回执") || s.contains("页面自检") || s.contains("🎯 上报任务")
                || s.contains("🎯 打开任务页") || s.contains("已开始计时")
                || s.contains("\tat ") || s.contains("at io.github.");
    }

    @Test public void everyMarkerIsDetected() {
        for (String marker : LogNoisePolicy.MARKERS) {
            assertTrue("marker: " + marker, LogNoisePolicy.containsMarker("前缀 " + marker + " 后缀"));
            assertTrue("marker full: " + marker, LogNoisePolicy.isNoise("前缀" + marker + "后缀"));
        }
        assertTrue(LogNoisePolicy.markerCount() >= 60);
    }

    @Test public void plainResultsAreNotNoise() {
        assertFalse(LogNoisePolicy.isNoise("庄园收取完成，金币+10"));
        assertFalse(LogNoisePolicy.isNoise("开始执行"));
        assertFalse(LogNoisePolicy.isNoise("森林签到成功"));
        assertFalse(LogNoisePolicy.isNoise("能量球收取 30g"));
        assertFalse(LogNoisePolicy.containsMarker("今天的任务已经全部完成"));
    }

    @Test public void basicNoiseRules() {
        assertTrue(LogNoisePolicy.isNoise(null));
        assertTrue(LogNoisePolicy.isNoise(""));
        assertTrue(LogNoisePolicy.isNoise("a".repeat(401)));
        assertTrue(LogNoisePolicy.isNoise("第一行\n第二行"));
        assertTrue(LogNoisePolicy.isNoise("FOO: 接口返回"));
        assertTrue(LogNoisePolicy.isNoise("[TAG]Foo 测试日志"));
        assertFalse(LogNoisePolicy.isNoise("x".repeat(400)));
    }

    @Test public void overlappingAndEmojiMarkers() {
        assertTrue(LogNoisePolicy.containsMarker("broadcastBroadcast"));
        assertTrue(LogNoisePolicy.containsMarker("xxalipays://ok"));
        assertTrue(LogNoisePolicy.containsMarker("看这个 🫥 表情"));
        assertTrue(LogNoisePolicy.containsMarker("abc\uD83C\uDFAF 打开任务页xyz"));
        assertFalse(LogNoisePolicy.containsMarker("🦮 未知表情"));
    }

    @Test public void matchesLegacyOverCorpus() {
        Random random = new Random(20261223L);
        String alphabet = "0123456789abcdefABCDEF :,-_[]{}()中文森林庄园收取完成开始执行广播探测\n\t";
        for (int i = 0; i < 3000; i++) {
            int len = random.nextInt(80);
            StringBuilder sb = new StringBuilder(len);
            for (int j = 0; j < len; j++) {
                sb.append(alphabet.charAt(random.nextInt(alphabet.length())));
            }
            String s = sb.toString();
            assertEquals("case " + i + ": " + s, legacy(s), LogNoisePolicy.isNoise(s));
        }
        String[] samples = {
                "[账号1]开始执行", "庄园日志: 完成", "RUNTIME: x", "A: b", "a:b", "100: 2",
                "https://example.com", "查询进度[3/5]", "抽奖[第2次]", "Set-Cookie: a=b",
                "Content-Type: application/json", "at io.github.Foo.bar(Foo.java:1)",
                "\tat io.github.Foo.bar(Foo.java:1)", "dry\u2011run", "dry-run"
        };
        for (String s : samples) {
            assertEquals(s, legacy(s), LogNoisePolicy.isNoise(s));
        }
    }
}
