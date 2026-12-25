package io.github.daqinshihuang.sesame.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import io.github.daqinshihuang.sesame.util.idMap.HealthIslandGiftMap;

/**
 * 健康岛红包碎片兑换的可兑换礼品选项（id 为服务端 prizeId）。
 */
public class HealthIslandGift extends IdAndName {

    private static List<HealthIslandGift> list;

    public HealthIslandGift(String i, String n) {
        id = i;
        name = n;
    }

    public static List<HealthIslandGift> getList() {
        if (list == null) {
            list = new ArrayList<>();
            for (Map.Entry<String, String> entry : HealthIslandGiftMap.getMap().entrySet()) {
                list.add(new HealthIslandGift(entry.getKey(), entry.getValue()));
            }
        }
        return list;
    }

    public static void clear() {
        list = null;
    }

}
