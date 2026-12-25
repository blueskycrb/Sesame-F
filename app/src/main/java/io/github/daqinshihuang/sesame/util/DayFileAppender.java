package io.github.daqinshihuang.sesame.util;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 按天分文件追加日志（稳定性组件共用，无需改动 FileUtil）。
 *
 * <p>输出目录固定为 {@link FileUtil#LOG_DIRECTORY_FILE}，命名 {@code <prefix>.yyyy-MM-dd.log}，
 * 与现有 crash.日期.log 保持一致。单文件上限 2MB，避免长期运行把磁盘写满。
 * 崩溃/事件路径专用，全程 try-catch，不依赖 Log 类。
 */
public final class DayFileAppender {

    private static final long MAX_FILE_BYTES = 2L * 1024 * 1024;

    private DayFileAppender() {
    }

    public static void append(String prefix, String text) {
        try {
            File dir = FileUtil.LOG_DIRECTORY_FILE;
            if (dir == null) {
                return;
            }
            if (!dir.exists() && !dir.mkdirs()) {
                return;
            }
            String day = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
            String safePrefix = prefix == null ? "event" : prefix.replaceAll("[^A-Za-z0-9_]", "");
            File file = new File(dir, safePrefix + "." + day + ".log");
            if (file.length() > MAX_FILE_BYTES) {
                return;
            }
            try (OutputStreamWriter writer = new OutputStreamWriter(
                    new FileOutputStream(file, true), StandardCharsets.UTF_8)) {
                writer.write(text);
            }
        } catch (Throwable ignored) {
        }
    }
}
