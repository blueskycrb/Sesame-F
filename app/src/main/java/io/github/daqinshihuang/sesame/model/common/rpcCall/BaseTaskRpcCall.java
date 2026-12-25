/*
 * ===== Sesame-F 能力融合 =====
 * 本文件移植自上游：Xu (Sure-Xu)
 * 原包名：见对应上游仓库（已隔离）
 * 现包名：io.github.daqinshihuang.sesame
 * 说明：保留上游版权与原有能力，仅统一包名、导入与兼容接口。
 */
package io.github.daqinshihuang.sesame.model.common.rpcCall;

/**
 * 公共任务处理（兼容旧入口）。
 * <p>此前与 {@link BasePromoTaskRpcCall} 是两份逐字重复的实现，且本类
 * {@code taskTrigger} 调用的参数顺序写成了 {@code taskId, stageCode, appletId}（正确顺序是
 * {@code appletId, stageCode, taskId}），导致报名/完成/领奖全部打空。
 * 现统一继承推广任务基类，只保留一份实现，旧调用点 {@code BaseTaskRpcCall.xxx} 继续可用。
 *
 * @author xiong
 */
public class BaseTaskRpcCall extends BasePromoTaskRpcCall {
}
