package io.github.daqinshihuang.sesame.util.log;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 日志噪声判定（总记录 / 分类记录过滤器）。
 *
 * <p>基线 {@code Log.isRecordNoise} 对每条日志做 60 多次 {@code String.contains} 与一次正则
 * {@code find}，且每次调用都从第一个关键字重新扫描整串。这里把全部关键字编译进一棵
 * Aho-Corasick 自动机，一次线性扫描即可判断是否命中任意关键字，语义与基线逐字一致。
 *
 * <p>纯逻辑、无 Android 依赖；构建一次后线程安全（只读）。
 */
public final class LogNoisePolicy {

    /** 超过该长度的日志一律视为技术过程（完整 RPC 报文 / 堆栈）。 */
    public static final int MAX_PLAIN_LENGTH = 400;

    /**
     * 技术 tag 前缀：Hook、接口层和类名过程播报不属于日常结果记录。
     * <p>与基线 {@code Log.TECH_TAG_PREFIX} 完全一致。
     */
    private static final Pattern TECH_TAG_PREFIX = Pattern.compile(
            "^(\\[[^\\]]{0,16}\\])?[A-Za-z][A-Za-z0-9_$.]{1,32}(, |: |:|：| |[\\u4e00-\\u9fa5])");

    /**
     * 噪声关键字（顺序与基线一致，去重后交给自动机）。
     * <p>只增不改：任何关键字缺失都会让结果型日志重新混进总记录 / 分类记录页。
     */
    static final String[] MARKERS = {
            "http://", "https://", "alipays://",
            "-> {", "响应=", "返回 code=", "error:", "Error:",
            "MtopUtil", "MtopService", "MtopTrace", "HttpTrace",
            "观察点", "已挂载", "dry-run", "dry\u2011run", "mk1",
            "CaptchaDialogUtil", "rdsCaptchaHandle", "Hook", "BinderProxy",
            "间隔限制", "设置定时唤醒", "capture hooks", "loadClass", "ClassLoader",
            "Registering handler", "过滑块", "{\"", "| method:",
            "rpc response", "服务器时间", "能量成熟时间", "收取耗时",
            "🔍探测", "subjectAltNames", "Content-Type:", "Set-Cookie",
            "查询进度", "抽奖[第", "保护罩查询", "刷新进度[",
            "广播", "broadcast", "Broadcast", "intent:Intent", "Intent {",
            "Activity 显示", "send active status",
            "🔬", "🕶️", "🫥",
            "注入脚本", "注入页面", "探针", "点击回执", "页面自检",
            "🎯 上报任务", "🎯 打开任务页", "已开始计时",
            "\tat ", "at io.github."
    };

    private static final Node[] NODES = buildAutomaton();

    private LogNoisePolicy() {
    }

    /**
     * 是否属于不该写入「总记录 / 分类记录」的技术噪声。
     * <p>与基线 {@code Log.isRecordNoise} 行为一致：空串、超长、多行、技术 tag 前缀或任一关键字命中即噪声。
     */
    public static boolean isNoise(String s) {
        if (s == null || s.isEmpty()) {
            return true;
        }
        if (s.length() > MAX_PLAIN_LENGTH) {
            return true;
        }
        if (s.indexOf('\n') >= 0) {
            return true;
        }
        char c0 = s.charAt(0);
        boolean maybeTech = c0 == '[' || (c0 >= 'A' && c0 <= 'Z') || (c0 >= 'a' && c0 <= 'z');
        if (maybeTech && TECH_TAG_PREFIX.matcher(s).find()) {
            return true;
        }
        return containsMarker(s);
    }

    /** 单遍扫描：任意关键字命中返回 true。 */
    public static boolean containsMarker(String s) {
        if (s == null || s.isEmpty()) {
            return false;
        }
        final Node[] nodes = NODES;
        int state = 0;
        for (int i = 0, n = s.length(); i < n; i++) {
            char c = s.charAt(i);
            int next = nodes[state].next(c);
            while (state != 0 && next < 0) {
                state = nodes[state].fail;
                next = nodes[state].next(c);
            }
            state = next >= 0 ? next : 0;
            if (nodes[state].terminal) {
                return true;
            }
        }
        return false;
    }

    /** 关键字总数（供审计 / 测试校准）。 */
    public static int markerCount() {
        return MARKERS.length;
    }

    private static Node[] buildAutomaton() {
        List<Node> nodes = new ArrayList<>();
        nodes.add(new Node());
        for (String marker : MARKERS) {
            if (marker == null || marker.isEmpty()) {
                continue;
            }
            int cur = 0;
            for (int i = 0; i < marker.length(); i++) {
                char c = marker.charAt(i);
                int next = nodes.get(cur).next(c);
                if (next < 0) {
                    next = nodes.size();
                    nodes.add(new Node());
                    nodes.get(cur).put(c, next);
                }
                cur = next;
            }
            nodes.get(cur).terminal = true;
        }

        Node[] array = nodes.toArray(new Node[0]);
        // BFS 构建失配指针；同时向下传递终止标记，扫描时只看当前状态的 terminal 即可
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        for (int c = 0; c < 128; c++) {
            int child = array[0].next((char) c);
            if (child >= 0) {
                array[child].fail = 0;
                queue.add(child);
            }
        }
        // 根节点非 ASCII 子节点也要入队（根节点数组只有少量条目）
        for (int i = 0; i < array[0].otherCount; i++) {
            int child = array[0].otherVals[i];
            array[child].fail = 0;
            queue.add(child);
        }
        while (!queue.isEmpty()) {
            int cur = queue.poll();
            Node node = array[cur];
            for (int c = 0; c < 128; c++) {
                int child = node.next((char) c);
                if (child < 0) {
                    continue;
                }
                int f = node.fail;
                int target = array[f].next((char) c);
                while (f != 0 && target < 0) {
                    f = array[f].fail;
                    target = array[f].next((char) c);
                }
                array[child].fail = target >= 0 && target != child ? target : 0;
                if (array[array[child].fail].terminal) {
                    array[child].terminal = true;
                }
                queue.add(child);
            }
            for (int i = 0; i < node.otherCount; i++) {
                char c = node.otherKeys[i];
                int child = node.otherVals[i];
                int f = node.fail;
                int target = array[f].next(c);
                while (f != 0 && target < 0) {
                    f = array[f].fail;
                    target = array[f].next(c);
                }
                array[child].fail = target >= 0 && target != child ? target : 0;
                if (array[array[child].fail].terminal) {
                    array[child].terminal = true;
                }
                queue.add(child);
            }
        }
        return array;
    }

    /** 自动机节点：ASCII 用定长数组（无装箱），其余字符用小型线性表（非 ASCII 关键字很少）。 */
    private static final class Node {
        int[] ascii;
        char[] otherKeys;
        int[] otherVals;
        int otherCount;
        int fail;
        boolean terminal;

        int next(char c) {
            if (c < 128) {
                return ascii == null ? -1 : ascii[c];
            }
            for (int i = 0; i < otherCount; i++) {
                if (otherKeys[i] == c) {
                    return otherVals[i];
                }
            }
            return -1;
        }

        void put(char c, int value) {
            if (c < 128) {
                if (ascii == null) {
                    ascii = new int[128];
                    for (int i = 0; i < 128; i++) {
                        ascii[i] = -1;
                    }
                }
                ascii[c] = value;
                return;
            }
            if (otherKeys == null) {
                otherKeys = new char[4];
                otherVals = new int[4];
            }
            if (otherCount == otherKeys.length) {
                char[] keys = new char[otherCount * 2];
                int[] vals = new int[otherCount * 2];
                System.arraycopy(otherKeys, 0, keys, 0, otherCount);
                System.arraycopy(otherVals, 0, vals, 0, otherCount);
                otherKeys = keys;
                otherVals = vals;
            }
            otherKeys[otherCount] = c;
            otherVals[otherCount] = value;
            otherCount++;
        }
    }
}
