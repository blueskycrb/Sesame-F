package io.github.daqinshihuang.sesame.model.base;

import java.util.ArrayList;
import java.util.List;

import io.github.daqinshihuang.sesame.data.Model;
import io.github.daqinshihuang.sesame.model.extensions.ExtensionsHandle;
import io.github.daqinshihuang.sesame.model.normal.answerAI.AnswerAI;
import io.github.daqinshihuang.sesame.model.normal.base.BaseModel;
import io.github.daqinshihuang.sesame.model.task.ancientTree.AncientTree;
import io.github.daqinshihuang.sesame.model.task.antAnimalGuess.AntAnimalGuess;
import io.github.daqinshihuang.sesame.model.task.antBookRead.AntBookRead;
import io.github.daqinshihuang.sesame.model.task.antDodo.AntDodo;
import io.github.daqinshihuang.sesame.model.task.antFarm.AntFarm;
import io.github.daqinshihuang.sesame.model.task.antForest.AntForestV2;
import io.github.daqinshihuang.sesame.model.task.friend.FriendAddModel;
import io.github.daqinshihuang.sesame.model.task.friend.FriendCleanupModel;
import io.github.daqinshihuang.sesame.model.task.antMember.AntMember;
import io.github.daqinshihuang.sesame.model.task.antMember.ParcelJourney;
import io.github.daqinshihuang.sesame.model.task.antOcean.AntOcean;
import io.github.daqinshihuang.sesame.model.task.antOrchard.AntOrchard;
import io.github.daqinshihuang.sesame.model.task.antSports.AntSports;
import io.github.daqinshihuang.sesame.model.task.antStall.AntStall;
import io.github.daqinshihuang.sesame.model.task.consumeGold.ConsumeGold;
import io.github.daqinshihuang.sesame.model.task.dailyCash.DailyCash;
import io.github.daqinshihuang.sesame.model.task.dayDaySave.DayDaySave;
import io.github.daqinshihuang.sesame.model.task.goldenbeans.goldenbeans;
import io.github.daqinshihuang.sesame.model.task.greenFinance.GreenFinance;
import io.github.daqinshihuang.sesame.model.task.localTheme.LocalTheme;
import io.github.daqinshihuang.sesame.model.task.luckCard.LuckCardStatus;
import io.github.daqinshihuang.sesame.model.task.manual.ManualTaskModel;
import io.github.daqinshihuang.sesame.model.task.other.OtherTask;
import io.github.daqinshihuang.sesame.model.task.friendManage.FriendManage;
import io.github.daqinshihuang.sesame.model.task.plantingFlowers.PlantingFlowers;
import io.github.daqinshihuang.sesame.model.task.promoprodRewards.PromoprodRewards;
import io.github.daqinshihuang.sesame.model.task.protectEcology.ProtectEcology;
import io.github.daqinshihuang.sesame.model.task.sesameDog.SesameDog;
import io.github.daqinshihuang.sesame.model.task.sesameSports.SesameSports;
import io.github.daqinshihuang.sesame.model.task.videoRewards.VideoRewards;
import lombok.Getter;

public class ModelOrder {

    @Getter
    private static final List<Class<? extends Model>> clazzList = new ArrayList<>();

    static {
<<<<<<< HEAD
        // ===== 精简版：只保留 基础 + 森林 / 海洋 / 庄园 / 农场 / 会员 五个活动 =====
        // 其余模块源码全部保留（可编译、可随时回退），仅从调度注册表移除：
        //   - 配置页只显示已注册模块（Model.getGroupModelConfig 基于 modelArray）
        //   - 一轮执行 startAllTask 只跑已注册模块
        clazzList.add(BaseModel.class);      // 基础：全局开关、执行间隔等公共配置（必须保留）
        clazzList.add(AntForestV2.class);    // 森林（可多次收取能量）
        clazzList.add(AntFarm.class);        // 庄园
        clazzList.add(AntOrchard.class);     // 农场
        clazzList.add(AntOcean.class);       // 海洋
        clazzList.add(AntMember.class);      // 会员
        // ===== 以下模块在精简版中停用（源码保留，取消注释即可恢复）=====
        // clazzList.add(FriendCleanupModel.class);
        // clazzList.add(AncientTree.class);
        // clazzList.add(AntStall.class);
        // clazzList.add(ProtectEcology.class);
        // clazzList.add(AntDodo.class);
        // clazzList.add(AntAnimalGuess.class);
        // clazzList.add(PlantingFlowers.class);
        // clazzList.add(AntSports.class);
        // clazzList.add(SesameDog.class);
        // clazzList.add(SesameSports.class);
        // clazzList.add(ParcelJourney.class);
        // clazzList.add(GreenFinance.class);
        // clazzList.add(ConsumeGold.class);
        // clazzList.add(goldenbeans.class);
        // clazzList.add(OtherTask.class);
        // clazzList.add(ManualTaskModel.class);
        // clazzList.add(FriendManage.class);
        // clazzList.add(FriendAddModel.class);
        // clazzList.add(VideoRewards.class);
        // clazzList.add(DayDaySave.class);
        // clazzList.add(DailyCash.class);
        // clazzList.add(LocalTheme.class);
        // clazzList.add(LuckCardStatus.class);
        // clazzList.add(PromoprodRewards.class);
        // clazzList.add(HealthIslandRewards.class);
        // clazzList.add(AnswerAI.class);
        // AntBookRead / OmegakoiTown 为 GR 上游遗留的未完工模块，一直保持休眠不注册。
=======
        clazzList.add(BaseModel.class);
        clazzList.add(AntForestV2.class);
        // 无纸阅读与读书听书自动任务统一归入「读书听书」配置小节
        clazzList.add(AntBookRead.class);
        clazzList.add(FriendCleanupModel.class);
        clazzList.add(AncientTree.class);
        clazzList.add(AntFarm.class);
        clazzList.add(AntStall.class);
        clazzList.add(AntOrchard.class);
        clazzList.add(ProtectEcology.class);
        clazzList.add(AntDodo.class);
        clazzList.add(AntAnimalGuess.class);
        clazzList.add(PlantingFlowers.class);
        clazzList.add(AntOcean.class);
        clazzList.add(AntSports.class);
        clazzList.add(SesameDog.class);
        clazzList.add(SesameSports.class);
        clazzList.add(AntMember.class);
        clazzList.add(ParcelJourney.class);
        clazzList.add(GreenFinance.class);
        clazzList.add(ConsumeGold.class);
        clazzList.add(goldenbeans.class);
        clazzList.add(OtherTask.class);
        clazzList.add(FriendManage.class);
        clazzList.add(FriendAddModel.class);
        clazzList.add(VideoRewards.class);
        clazzList.add(DayDaySave.class);
        clazzList.add(DailyCash.class);
        clazzList.add(LocalTheme.class);
        clazzList.add(LuckCardStatus.class);
        clazzList.add(PromoprodRewards.class);
        // OmegakoiTown 为 GR 上游遗留的未完工模块，无配置开关且状态键冲突，
        // 保持休眠不注册（见 docs/融合说明与冲突解决.md §2.6）。源码保留可编译，需要时再启用。
        clazzList.add(AnswerAI.class);
        // 手动任务是按需点一次的脚本，固定放「其他」分组最下方，避免夹在自动任务中间
        clazzList.add(ManualTaskModel.class);
>>>>>>> upstream/main

        ExtensionsHandle.handleAlphaRequest("ModelOrder", "addExtensionsClass", clazzList);
    }
}
