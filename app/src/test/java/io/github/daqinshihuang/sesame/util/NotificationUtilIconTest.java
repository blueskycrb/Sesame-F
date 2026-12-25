package io.github.daqinshihuang.sesame.util;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.Test;

/** Static regression guard for notifications posted through the host application context. */
public class NotificationUtilIconTest {
    private static final Path SOURCE = Paths.get(
            "src/main/java/io/github/daqinshihuang/sesame/util/NotificationUtil.java");

    @Test
    public void hostNotificationsUseSystemResolvableSmallIcon() throws Exception {
        String source = new String(Files.readAllBytes(SOURCE), StandardCharsets.UTF_8);

        assertTrue(source.contains("setSmallIcon(android.R.drawable.stat_notify_sync)"));
        assertFalse(source.contains("setSmallIcon(R.drawable."));
        assertFalse(source.contains("setLargeIcon(") && source.contains("BitmapFactory.decodeResource"));
    }
}
