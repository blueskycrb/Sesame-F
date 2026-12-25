package io.github.daqinshihuang.sesame.model.task.antMember;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

public final class MidnightWindow {
    private MidnightWindow() {}
    private static final ZoneId BEIJING = ZoneId.of("Asia/Shanghai");

    public static long next(long now) {
        ZonedDateTime local = Instant.ofEpochMilli(now).atZone(BEIJING);
        return local.toLocalDate().plusDays(1).atStartOfDay(BEIJING).toInstant().toEpochMilli();
    }

    public static boolean open(long now, long target) {
        return now >= target && now - target < 15_000L;
    }
}
