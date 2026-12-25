package io.github.daqinshihuang.sesame.model.task.antGame;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 抓包学习到的游戏协议模板（{@link GameSpec}）的存储策略：
 * 容量上限、TTL 淘汰、按 key 去重取最新、按 appId + channel 匹配优先级。
 *
 * <p>现状问题（antGame/ 模块）：
 * <ul>
 *   <li>{@code GameSpecStore.specs} 是无界 {@code ArrayList}：每学习到一个新协议就追加，
 *       {@code upsert} 仅按 {@code appId|gid|action} 去重，channel 变化也会不断新增，
 *       长期运行后配置文件持续膨胀；</li>
 *   <li>没有 TTL：早已下线的小游戏协议永久保留，且 {@link GameSpecStore#matchAppId(String)}
 *       只取列表里第一个 appId 相同的模板，可能命中过期/旧渠道的模板；</li>
 *   <li>{@code upsert} 遇到 channel/version/host 完全相同的模板直接 return，
 *       不刷新 learnedAt、不落盘——TTL 无法续期；</li>
 *   <li>目前只有按 appId 匹配，无法区分同一 appId 在不同场景（channel）下的协议，
 *       金豆乐园等跨场景复用同一小游戏时可能拿到上一场景的 channel。</li>
 * </ul>
 *
 * <p>本类只做纯逻辑策略（不读写文件），由 {@code GameSpecStore} 在加载/写入/匹配时调用。
 * 无 Android / Xposed 依赖。
 */
public final class GameSpecStorePolicy {

    /** 最多保留的协议模板数（超出按 learnedAt 从旧到新淘汰）。 */
    public static final int MAX_SPECS = 64;
    /** 协议模板有效期：30 天未再学习到即淘汰。 */
    public static final long TTL_MS = 30L * 24L * 60L * 60L * 1000L;

    private GameSpecStorePolicy() {
    }

    /** 模板是否已过期：有 learnedAt 且超过 TTL；learnedAt<=0（旧文件）视为不过期。 */
    public static boolean isExpired(GameSpec spec, long nowMillis) {
        if (spec == null) {
            return true;
        }
        if (spec.learnedAt <= 0L) {
            return false;
        }
        return nowMillis - spec.learnedAt > TTL_MS;
    }

    /** 模板当前是否可用：replaySafe 且未过期。 */
    public static boolean isUsable(GameSpec spec, long nowMillis) {
        return spec != null && spec.replaySafe() && !isExpired(spec, nowMillis);
    }

    /**
     * 同 key 模板是否应被新模板替换：新模板合法且有更新的 learnedAt（允许相等，用于续期）。
     */
    public static boolean shouldReplace(GameSpec oldSpec, GameSpec fresh) {
        if (fresh == null || !fresh.replaySafe()) {
            return false;
        }
        if (oldSpec == null) {
            return true;
        }
        if (fresh.learnedAt <= 0L) {
            return false;
        }
        return fresh.learnedAt >= oldSpec.learnedAt;
    }

    /**
     * 清洗列表：去掉 null / 不可重放 / 已过期；按 {@link GameSpec#key()} 去重保留 learnedAt 最新；
     * 按 learnedAt 降序排序；超出 maxSpecs（<=0 用 {@link #MAX_SPECS}）截断。
     * 返回新列表，不修改入参。
     */
    public static List<GameSpec> sanitize(List<GameSpec> input, long nowMillis, int maxSpecs) {
        List<GameSpec> out = new ArrayList<>();
        if (input == null || input.isEmpty()) {
            return out;
        }
        int limit = maxSpecs <= 0 ? MAX_SPECS : maxSpecs;
        Map<String, GameSpec> byKey = new LinkedHashMap<>();
        for (GameSpec spec : input) {
            if (!isUsable(spec, nowMillis)) {
                continue;
            }
            String key = spec.key();
            GameSpec old = byKey.get(key);
            if (old == null || spec.learnedAt >= old.learnedAt) {
                byKey.put(key, spec);
            }
        }
        out.addAll(byKey.values());
        Collections.sort(out, new Comparator<GameSpec>() {
            @Override
            public int compare(GameSpec a, GameSpec b) {
                return Long.compare(b.learnedAt, a.learnedAt);
            }
        });
        if (out.size() > limit) {
            return new ArrayList<>(out.subList(0, limit));
        }
        return out;
    }

    /**
     * 按 appId 匹配模板：给出 channel 时优先精确匹配该 channel，找不到再回退第一个 appId 匹配项
     * （保持旧行为兼容）；入参 spec 需为已清洗列表。无匹配返回 null。
     */
    public static GameSpec match(List<GameSpec> specs, String appId, String channel) {
        if (specs == null || specs.isEmpty() || appId == null) {
            return null;
        }
        String id = appId.trim();
        if (id.isEmpty()) {
            return null;
        }
        String ch = channel == null ? "" : channel.trim();
        GameSpec fallback = null;
        for (GameSpec spec : specs) {
            if (spec == null || !spec.replaySafe() || !id.equals(spec.appId)) {
                continue;
            }
            if (!ch.isEmpty() && ch.equals(spec.channel)) {
                return spec;
            }
            if (fallback == null) {
                fallback = spec;
            }
        }
        return fallback;
    }

    /** 统计当前可用模板数量（调试/审计用）。 */
    public static int countUsable(List<GameSpec> specs, long nowMillis) {
        if (specs == null) {
            return 0;
        }
        int n = 0;
        for (GameSpec spec : specs) {
            if (isUsable(spec, nowMillis)) {
                n++;
            }
        }
        return n;
    }
}
