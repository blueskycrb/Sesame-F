package io.github.daqinshihuang.sesame.model.task.antFarm;

import org.json.JSONObject;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 庄园「按账号的重试冷却」状态持久化。
 *
 * <p>现状问题（AntFarm.java:153）：
 * {@code bigEaterRetryAfterByUid} 是进程内 {@code HashMap}，加饭卡命中 311「仍在进食」后
 * 记 30 分钟冷却（{@link #DEFAULT_COOLDOWN_MS}）。支付宝进程被杀/重启后这张表全丢，
 * 会立刻对仍在进食的小鸡重发加饭卡，浪费请求、放大风控信号；多账号轮转时重启同样丢失。
 *
 * <p>本类把「账号 → 冷却截止时刻」序列化成 JSON 串，由调用方注入读写回调
 * （{@link Persister}），从而不依赖 Android/FileUtil，可独立测试。
 * 读取时自动丢弃已过期条目；跨天不额外处理——冷却以绝对时刻为准，重启后仍有效直到过期。
 *
 * <p>纯逻辑类，无 Android / Xposed 依赖。
 */
public final class FarmRetryStateStore {

    /** 加饭卡仍在进食的默认冷却：30 分钟（与 AntFarm.BIG_EATER_RETRY_INTERVAL_MS 一致）。 */
    public static final long DEFAULT_COOLDOWN_MS = 30 * 60 * 1000L;

    /** 状态存储键：默认给加饭卡用；也可为其它道具复用同一套机制。 */
    public static final String KEY_BIG_EATER = "bigEater";

    /** 最小持久化载体：把整份 JSON 串读写到任意介质（文件 / SharedPreferences / 内存）。 */
    public interface Persister {
        String read();

        void write(String json);
    }

    private final Persister persister;
    private final Map<String, Long> retryAfterByKey = new LinkedHashMap<>();

    public FarmRetryStateStore(Persister persister) {
        this.persister = persister;
        load();
    }

    /** 从介质载入；坏串/非当天结构一律忽略，不影响在途状态。 */
    private void load() {
        if (persister == null) {
            return;
        }
        try {
            String json = persister.read();
            if (json == null || json.isEmpty()) {
                return;
            }
            JSONObject root = new JSONObject(json);
            for (Iterator<String> it = root.keys(); it.hasNext(); ) {
                String key = it.next();
                long until = root.optLong(key, -1L);
                if (until > 0) {
                    retryAfterByKey.put(key, until);
                }
            }
        } catch (Throwable ignored) {
            // 坏文件不阻塞主流程
        }
    }

    private void save() {
        if (persister == null) {
            return;
        }
        try {
            JSONObject root = new JSONObject();
            for (Map.Entry<String, Long> e : retryAfterByKey.entrySet()) {
                root.put(e.getKey(), e.getValue());
            }
            persister.write(root.toString());
        } catch (Throwable ignored) {
        }
    }

    /** 复合键：用途 + 账号，避免加饭卡与其它道具冷却串味。 */
    public static String key(String purpose, String accountKey) {
        return purpose + "::" + (accountKey == null ? "" : accountKey);
    }

    /**
     * 冷却中返回 true 并顺带清理已过期条目；调用方据此跳过本次道具请求。
     *
     * @param nowMillis 当前时刻
     */
    public boolean inCooldown(String key, long nowMillis) {
        Long until = retryAfterByKey.get(key);
        if (until == null) {
            return false;
        }
        if (nowMillis < until) {
            return true;
        }
        retryAfterByKey.remove(key);
        save();
        return false;
    }

    /** 命中「仍在进食」：记一段冷却并落盘。 */
    public void markCooldown(String key, long nowMillis, long cooldownMs) {
        long ms = cooldownMs > 0 ? cooldownMs : DEFAULT_COOLDOWN_MS;
        retryAfterByKey.put(key, nowMillis + ms);
        save();
    }

    /** 道具用成功：清除该键冷却并落盘。 */
    public void clear(String key) {
        if (retryAfterByKey.remove(key) != null) {
            save();
        }
    }

    /** 清理所有已过期条目，返回清理条数（防历史键无限累积）。 */
    public int purgeExpired(long nowMillis) {
        int n = 0;
        Iterator<Map.Entry<String, Long>> it = retryAfterByKey.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue() <= nowMillis) {
                it.remove();
                n++;
            }
        }
        if (n > 0) {
            save();
        }
        return n;
    }

    /** 当前未过期条目数（测试 / 审计用）。 */
    public int size() {
        return retryAfterByKey.size();
    }
}
