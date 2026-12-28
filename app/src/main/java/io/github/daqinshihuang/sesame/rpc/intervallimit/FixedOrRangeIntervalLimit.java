package io.github.daqinshihuang.sesame.rpc.intervallimit;

import lombok.Getter;
import lombok.Setter;

import java.util.concurrent.ThreadLocalRandom;

public class FixedOrRangeIntervalLimit implements IntervalLimit {

    private final Boolean fixedOrRange;

    private final Integer fixedInt;

    private final Integer rangeMin;

    private final Integer rangeMax;

    @Getter
    @Setter
    private Long time = 0L;

    /**
     * 间隔缩放倍数：大于 1 时按比例缩短实际间隔（< 1 一律按 1 处理）。
     * <p>森林「并发收取」窗口内把公共节流按线程数放宽，否则各线程都堵在同一个间隔锁上，
     * 并发只是换了个地方排队。默认 1.0，其它模块行为不变。
     */
    private volatile double speedFactor = 1.0d;

    /**
     * 缩放后的间隔下限（毫秒）。
     * <p>并发线程数可以开到 20，若按原样相除会把一次请求压到几毫秒，等于停止节流。
     * 40 毫秒是「多线程还能抢到先手」与「不把接口打成洪水」之间的折中，再往上加线程也不会更快。
     */
    private static final int MIN_SCALED_INTERVAL_MS = 40;

    /** 设置间隔缩放倍数；小于等于 1 一律按 1（原速）处理。 */
    public void setSpeedFactor(double speedFactor) {
        this.speedFactor = speedFactor > 1.0d ? speedFactor : 1.0d;
    }

    public FixedOrRangeIntervalLimit(String fixedOrRangeStr, int min, int max) {
        if (min > max) {
            max = min;
        }
        if (fixedOrRangeStr != null && !fixedOrRangeStr.isEmpty()) {
            String[] split = fixedOrRangeStr.split("-");
            if (split.length == 2) {
                int rangeMinTmp, rangeMaxTmp;
                try {
                    rangeMinTmp = Math.max(Integer.parseInt(split[0]), min);
                } catch (Exception ignored) {
                    rangeMinTmp = min;
                }
                try {
                    rangeMaxTmp = Math.min(Integer.parseInt(split[1]), max);
                } catch (Exception ignored) {
                    rangeMaxTmp = max;
                }
                if (rangeMinTmp > rangeMaxTmp) {
                    rangeMaxTmp = rangeMinTmp;
                }
                fixedInt = null;
                rangeMin = rangeMinTmp;
                rangeMax = rangeMaxTmp + 1;
                fixedOrRange = false;
            } else {
                int fixedIntTmp;
                try {
                    fixedIntTmp = Integer.parseInt(fixedOrRangeStr);
                } catch (Exception ignored) {
                    fixedIntTmp = max;
                }
                fixedIntTmp = Math.max(fixedIntTmp, min);
                fixedIntTmp = Math.min(fixedIntTmp, max);
                fixedInt = fixedIntTmp;
                rangeMin = null;
                rangeMax = null;
                fixedOrRange = true;
            }
        } else {
            fixedInt = max;
            rangeMin = null;
            rangeMax = null;
            fixedOrRange = true;
        }
    }

    public Integer getInterval() {
        int interval;
        if (fixedOrRange) {
            interval = fixedInt;
        } else {
            interval = ThreadLocalRandom.current().nextInt(rangeMin, rangeMax);
        }
        double factor = speedFactor;
        if (factor <= 1.0d) {
            return interval;
        }
        // 缩放到毫秒级后仍要保留下限，避免线程数叠上去把间隔压成无限速
        return Math.max(MIN_SCALED_INTERVAL_MS, (int) (interval / factor));
    }

}
