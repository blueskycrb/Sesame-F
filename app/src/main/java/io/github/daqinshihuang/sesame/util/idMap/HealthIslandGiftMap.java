package io.github.daqinshihuang.sesame.util.idMap;

import java.util.Map;

import io.github.daqinshihuang.sesame.util.FileUtil;

/**
 * 健康岛红包碎片兑换：可兑换礼品 prizeId -> 展示名（含名称与消耗碎片）。
 * 由任务线程查询 {@code queryExchangeModule} 时自动抓取并保存，配置页读取后作为礼品勾选列表。
 */
public class HealthIslandGiftMap {

    private static final StringMapStore STORE = new StringMapStore(FileUtil::getHealthIslandGiftMap);

    public static Map<String, String> getMap() {
        return STORE.getMap();
    }

    public static String get(String key) {
        return STORE.get(key);
    }

    public static void add(String key, String value) {
        STORE.add(key, value);
    }

    public static void remove(String key) {
        STORE.remove(key);
    }

    public static void load(String userId) {
        STORE.load(userId);
    }

    public static boolean save(String userId) {
        return STORE.save(userId);
    }

}
