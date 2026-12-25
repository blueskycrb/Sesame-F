package io.github.daqinshihuang.sesame.model.task.antGame;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

import io.github.daqinshihuang.sesame.util.FileUtil;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.StringUtil;
import io.github.daqinshihuang.sesame.util.idMap.UserIdMap;
import io.github.daqinshihuang.sesame.ui.settings.WriteResultPolicy;

/** 按账号保存抓包学习到的游戏协议模板。 */
public final class GameSpecStore {

    private static final String TAG = "GameSpecStore";

    private static final List<GameSpec> specs = new ArrayList<>();
    private static String loadedUid;

    private GameSpecStore() {
    }

    private static synchronized void ensureLoaded() {
        String uid = UserIdMap.getCurrentUid();
        if (StringUtil.isEmpty(uid)) {
            specs.clear();
            loadedUid = null;
            return;
        }
        if (uid.equals(loadedUid)) {
            return;
        }
        specs.clear();
        loadedUid = uid;
        try {
            String body = FileUtil.readFromFile(FileUtil.getGameSpecsFile(uid));
            if (StringUtil.isEmpty(body)) {
                return;
            }
            JSONArray array = new JSONObject(body).optJSONArray("specs");
            if (array == null) {
                return;
            }
            // 旧文件可能累积了大量过期/重复/不可重放的模板：加载即按策略清洗
            List<GameSpec> loaded = new ArrayList<>();
            for (int i = 0; i < array.length(); i++) {
                GameSpec spec = GameSpec.fromJson(array.optJSONObject(i));
                if (spec != null) {
                    loaded.add(spec);
                }
            }
            specs.addAll(GameSpecStorePolicy.sanitize(
                    loaded, System.currentTimeMillis(), GameSpecStorePolicy.MAX_SPECS));
        } catch (Throwable t) {
            Log.err(TAG, "load err:", t);
        }
    }

    public static synchronized void upsert(GameSpec spec) {
        if (spec == null || !spec.replaySafe()) {
            return;
        }
        ensureLoaded();
        String uid = loadedUid;
        if (uid == null) {
            return;
        }
        boolean replaced = false;
        boolean changed = false;
        // 未带学习时间的调用方按当前时间落库，避免 TTL 判定为 0 导致永不续期
        if (spec.learnedAt <= 0L) {
            spec.learnedAt = System.currentTimeMillis();
        }
        for (int i = 0; i < specs.size(); i++) {
            GameSpec old = specs.get(i);
            if (old.key().equals(spec.key())) {
                // 同 key 且没有更新的学习时间直接忽略；一致但时间更新则续期落盘（TTL 续期）
                if (!GameSpecStorePolicy.shouldReplace(old, spec)) {
                    return;
                }
                changed = !old.channel.equals(spec.channel) || !old.version.equals(spec.version)
                        || !old.host.equals(spec.host);
                specs.set(i, spec);
                replaced = true;
                break;
            }
        }
        if (!replaced) {
            specs.add(spec);
            changed = true;
        }
        // 容量/TTL/去重统一由策略收口，超出上限淘汰最久未学习的模板
        List<GameSpec> cleaned = GameSpecStorePolicy.sanitize(
                specs, System.currentTimeMillis(), GameSpecStorePolicy.MAX_SPECS);
        specs.clear();
        specs.addAll(cleaned);
        save(uid);
        if (changed) {
            Log.record("游戏抓包🎮已学习[" + (StringUtil.isEmpty(spec.title) ? spec.appId : spec.title)
                    + "]#appId=" + spec.appId + "#gid=" + spec.gid);
        }
    }

    private static void save(String uid) {
        try {
            JSONArray array = new JSONArray();
            for (GameSpec spec : specs) {
                array.put(spec.toJson());
            }
            JSONObject root = new JSONObject();
            root.put("specs", array);
            if (!WriteResultPolicy.isSaved(FileUtil.write2File(root.toString(), FileUtil.getGameSpecsFile(uid)))) {
                Log.err(TAG, WriteResultPolicy.failedText("游戏规格"));
            }
        } catch (Throwable t) {
            Log.err(TAG, "save err:", t);
        }
    }

    public static synchronized GameSpec matchAppId(String appId) {
        return matchAppId(appId, null);
    }

    /**
     * 按 appId + 场景 channel 匹配模板：channel 精确匹配优先，找不到回退首个 appId 匹配项。
     * 金豆乐园等跨场景复用同一小游戏时传 channel，避免拿到上一场景的协议。
     */
    public static synchronized GameSpec matchAppId(String appId, String channel) {
        if (StringUtil.isEmpty(appId)) {
            return null;
        }
        ensureLoaded();
        return GameSpecStorePolicy.match(specs, appId, channel);
    }
}
