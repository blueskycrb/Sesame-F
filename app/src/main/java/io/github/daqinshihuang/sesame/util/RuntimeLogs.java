package io.github.daqinshihuang.sesame.util;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/** 只接受本地账号序号，HTTP 镜像仍用扁平文件名，绝不接收目录路径。 */
public final class RuntimeLogs {
    private RuntimeLogs() {}
    private static final Pattern ACCOUNT = Pattern.compile("a[1-9][0-9]{0,9}");
    public static String key(String label) {
        if (label == null || !label.startsWith("账号")) return "";
        String id = "a" + label.substring(2);
        return ACCOUNT.matcher(id).matches() ? id : "";
    }
    public static String group(String name) {
        if (!name.startsWith("runtime.")) return "";
        int end = name.indexOf('.', 8);
        String id = end > 8 ? name.substring(8, end) : "";
        return ACCOUNT.matcher(id).matches() ? id : "legacy";
    }
    public static String chronological(String name) {
        String id = group(name);
        return id.startsWith("a") ? "runtime." + name.substring(9 + id.length()) : name;
    }
    public static File directory(File root, String id) {
        return ACCOUNT.matcher(id).matches() ? new File(root, id) : root;
    }
    public static File resolve(File root, String name) {
        return new File(directory(root, group(name)), name);
    }
    public static File[] list(File root) {
        File[] items = root == null ? null : root.listFiles();
        if (items == null) return new File[0];
        List<File> result = new ArrayList<>();
        for (File item : items) {
            if (item.isFile()) result.add(item);
            else if (ACCOUNT.matcher(item.getName()).matches() && !java.nio.file.Files.isSymbolicLink(item.toPath())) {
                File[] logs = item.listFiles(f -> f.isFile() && f.getName().endsWith(".log")
                        && item.getName().equals(group(f.getName())));
                if (logs != null) Collections.addAll(result, logs);
            }
        }
        return result.toArray(new File[0]);
    }
    public static boolean matches(String name, String prefix) {
        return "runtime.legacy".equals(prefix) ? "legacy".equals(group(name)) : name.startsWith(prefix + ".");
    }
}
