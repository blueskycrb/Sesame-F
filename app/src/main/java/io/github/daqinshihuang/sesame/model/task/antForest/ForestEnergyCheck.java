package io.github.daqinshihuang.sesame.model.task.antForest;

import io.github.daqinshihuang.sesame.data.Model;
import io.github.daqinshihuang.sesame.model.base.TaskCommon;
import io.github.daqinshihuang.sesame.util.Log;

/**
 * 森林「收能量」轻量检查（独立于森林每日一次的整轮任务）。
 *
 * <p>由「打开支付宝」触发，每次满足触发间隔都会执行（一天可多次）：
 * 只收「自己 + 好友」的能量，不跑浇水、森林任务、道具、乐园、1V1 等其他森林步骤。
 * 若本轮森林整轮会跑（今日标记未写），由整轮内部收能量，这里不重复检查。
 */
public final class ForestEnergyCheck {

    private static final String TAG = "AntForestV2";

    private ForestEnergyCheck() {
    }

    /** 检查并收取自己+好友能量；@param trigger 触发来源（仅用于日志展示） */
    public static void checkAndCollect(String trigger) {
        try {
            if (TaskCommon.skipForestActionIfRestricted("收能量")) {
                return;
            }
            AntForestV2 forest = Model.getModel(AntForestV2.class);
            if (forest == null) {
                Log.i(TAG, "收能量检查：未找到森林模型实例，跳过");
                return;
            }
            Log.record("森林收能量检查🌳" + trigger + "#开始收取自己与好友能量");
            forest.collectEnergyOnly();
        } catch (Throwable t) {
            Log.err(TAG, "收能量检查 err:", t);
        }
    }
}
