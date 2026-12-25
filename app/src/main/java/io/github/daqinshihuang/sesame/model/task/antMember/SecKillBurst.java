package io.github.daqinshihuang.sesame.model.task.antMember;

import io.github.daqinshihuang.sesame.data.Model;
import io.github.daqinshihuang.sesame.data.ModelGroup;

/**
 * 整点秒杀的「爆发窗口」：这段时间内除了会员积分，其他模块一律让路。
 *
 * <p>秒杀的对手是同一秒内的其他请求，手机上同时跑森林偷能量、庄园任务、新村任务会抢 RPC 通道与
 * CPU，几百毫秒的排队就足以错过整点库存。所以整点前 15 秒到整点后 90 秒进入静默，只留秒杀自己。
 *
 * <p>只拦「新起一轮」的任务，不强杀正在跑的：正在跑的模块有自己的收尾与记账逻辑，
 * 强行中断会让今日概览、能量统计出现半轮数据。
 */
public final class SecKillBurst {

    /** 让路的模块 code：会员积分自己 */
    private static final String SELF_GROUP = "antMember";

    private static volatile long quietUntil = 0L;

    private SecKillBurst() {
    }

    /** 进入/延长爆发窗口。 */
    public static void begin(long durationMs) {
        quietUntil = Math.max(quietUntil, System.currentTimeMillis() + durationMs);
    }

    public static boolean isActive() {
        return System.currentTimeMillis() < quietUntil;
    }

    /** 剩余秒数，仅用于日志展示。 */
    public static long remainSeconds() {
        return Math.max(0L, (quietUntil - System.currentTimeMillis()) / 1000);
    }

    /** 该分组本轮是否应该让路。 */
    public static boolean shouldPause(ModelGroup group) {
        if (!isActive() || !yieldEnabled()) {
            return false;
        }
        return group == null || !SELF_GROUP.equals(group.getCode());
    }

    /** 用户开关：让路是拿「其他任务顺延」换秒杀成功率，交给自己决定。 */
    private static boolean yieldEnabled() {
        try {
            AntMember member = Model.getModel(AntMember.class);
            if (member == null) {
                return true;
            }
            return member.getMemberSecKillBurstYield().getValue() != Boolean.FALSE;
        } catch (Throwable t) {
            // 配置还没加载好时按开启处理：宁可让路，不要抢跑
            return true;
        }
    }
}
