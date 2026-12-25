package io.github.daqinshihuang.sesame.model.task.antForest;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 森林蹲点「批量合并策略」（优化点：合并无上限 + 窗口固定 500ms）。
 *
 * <p>现有 {@code EnergyWaitingManager.executePreciseWaitingTask} 把「成熟时刻相差 &lt; 500ms」
 * 的任务合并成一个批量收取，但有两个问题：
 * <ul>
 *   <li>合并数量没有上限：同一瞬间成熟的好友几十个时，会合成一个超大批量，正是服务端高频风控的
 *       触发条件，和 {@code ForestCollectThrottle} 的降档努力相互抵消；</li>
 *   <li>窗口固定 500ms，不随风控档位收紧：已经降档时仍按满速窗口合并，等于降档只放慢了请求间隔
 *       却没减少单次批量体积。</li>
 * </ul>
 * 本类把「哪些任务合并、合并多少、按什么顺序」抽成无 Android 依赖的纯逻辑：
 * 合并窗口随档位收窄、批量有硬上限、按成熟时刻排序保证先成熟的先收。
 */
public final class ForestBatchPlanner {

    /** L0~L3 的合并窗口（毫秒）：档位越高窗口越窄，减少同时凑一批的好友数。 */
    private static final long[] MERGE_WINDOW_MS = {500L, 350L, 200L, 0L};
    /** L0~L3 的单批上限：与 ForestCollectThrottle.BATCH_LIMIT 对齐但独立，防止超大批量。 */
    private static final int[] BATCH_CAP = {6, 3, 2, 1};

    private ForestBatchPlanner() {
    }

    /** 供单个任务比较的合并窗口；档位越界按 L3 最保守处理。 */
    public static long mergeWindowMs(int level) {
        int idx = clamp(level);
        return MERGE_WINDOW_MS[idx];
    }

    /** 单批最多合并的数量；档位越界按 L3 最保守处理。 */
    public static int batchCap(int level) {
        return BATCH_CAP[clamp(level)];
    }

    /**
     * 判断「其他任务的成熟时刻」是否可与「基准时刻」合并。
     *
     * @param baseTime   基准任务成熟时刻
     * @param otherTime  其他任务成熟时刻
     * @param level      当前风控档位
     */
    public static boolean canMerge(long baseTime, long otherTime, int level) {
        long window = mergeWindowMs(level);
        if (window <= 0) {
            return false;
        }
        long diff = Math.abs(otherTime - baseTime);
        return diff < window;
    }

    /**
     * 从候选时刻中选出与基准合并的一批（含基准本身），受 batchCap 限制。
     * 结果按成熟时刻升序，保证先成熟的先收；超出上限的留到下一轮，避免超大批量。
     *
     * @param baseTime    基准成熟时刻
     * @param otherTimes  其他候选成熟时刻
     * @param level       当前风控档位
     * @return 选中合并的成熟时刻列表（第一个是 baseTime）
     */
    public static List<Long> selectBatch(long baseTime, List<Long> otherTimes, int level) {
        int cap = batchCap(level);
        // base 是触发本轮的当前任务，必须保留；其余候选按时刻排序后补足 cap-1 个。
        List<Long> others = new ArrayList<>();
        if (otherTimes != null) {
            for (long t : otherTimes) {
                if (t != baseTime && canMerge(baseTime, t, level)) {
                    others.add(t);
                }
            }
        }
        others.sort(Comparator.naturalOrder());
        List<Long> chosen = new ArrayList<>();
        chosen.add(baseTime);
        for (long t : others) {
            if (chosen.size() >= cap) {
                break;
            }
            chosen.add(t);
        }
        // 整体按成熟时刻升序：先成熟的先收
        chosen.sort(Comparator.naturalOrder());
        return chosen;
    }

    private static int clamp(int level) {
        if (level < 0) {
            return 0;
        }
        if (level >= MERGE_WINDOW_MS.length) {
            return MERGE_WINDOW_MS.length - 1;
        }
        return level;
    }
}
