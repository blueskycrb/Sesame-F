/*
 * ===== Sesame-F 能力融合 =====
 * 本文件移植自上游：Xu (Sure-Xu)
 * 原包名：见对应上游仓库（已隔离）
 * 现包名：io.github.daqinshihuang.sesame
 * 说明：保留上游版权与原有能力，仅统一包名、导入与兼容接口。
 */
package io.github.daqinshihuang.sesame.model.task.videoRewards;

import androidx.core.app.NotificationCompat;
import io.github.daqinshihuang.sesame.data.ModelFields;
import io.github.daqinshihuang.sesame.data.ModelGroup;
import io.github.daqinshihuang.sesame.data.RuntimeInfo;
import io.github.daqinshihuang.sesame.data.modelFieldExt.BooleanModelField;
import io.github.daqinshihuang.sesame.data.modelFieldExt.IntegerModelField;
import io.github.daqinshihuang.sesame.data.task.ModelTask;
import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.model.base.TaskCommon;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.idMap.UserIdMap;
import org.json.JSONArray;
import org.json.JSONObject;

public final class VideoRewards extends ModelTask {
    private static final String NEXT_QUERY = "VideoRewards.nextWalletQuery";
    private IntegerModelField intervalHours;
    private IntegerModelField minimumPlaybackSeconds;
    private BooleanModelField reserve;

    @Override
    public String getName() {
        return "视频红包";
    }

    @Override
    public ModelGroup getGroup() {
        return ModelGroup.OTHER;
    }

    @Override
    public ModelFields getFields() {
        ModelFields modelFields = new ModelFields();
        IntegerModelField integerModelField = new IntegerModelField("intervalHours", "查询间隔(小时)", 6, 1, 24);
        this.intervalHours = integerModelField;
        modelFields.addField(integerModelField);
        IntegerModelField integerModelField2 = new IntegerModelField("minimumPlaybackSeconds", "最小真实播放时长(秒)", 15, 1, 3600);
        this.minimumPlaybackSeconds = integerModelField2;
        modelFields.addField(integerModelField2);
        BooleanModelField booleanModelField = new BooleanModelField("reserve", "预约可用视频任务", false);
        this.reserve = booleanModelField;
        modelFields.addField(booleanModelField);
        return modelFields;
    }

    boolean acceptsObservedState(ObservedVideoState observedVideoState, String str) {
        if (observedVideoState == null || str == null || !str.equals(observedVideoState.contentId)) {
            return false;
        }
        IntegerModelField integerModelField = this.minimumPlaybackSeconds;
        return observedVideoState.qualifies(integerModelField == null ? 15000L : ((long) integerModelField.getValue().intValue()) * 1000);
    }

    @Override
    public Boolean check() {
        String currentUid = UserIdMap.getCurrentUid();
        return Boolean.valueOf((!isEnable().booleanValue() || currentUid == null || currentUid.isEmpty() || TaskCommon.IS_ENERGY_TIME.booleanValue() || ApplicationHook.isOffline() || System.currentTimeMillis() < RuntimeInfo.getInstance().getLong(NEXT_QUERY, 0L).longValue()) ? false : true);
    }

    @Override
    public void run() {
        // 每轮重置统一节拍与守卫，并校验业务日预算
        VideoRewardsRequestGate.beginRound();
        if (check().booleanValue()) {
            if (VideoRewardsRequestGate.isStopped()) {
                return;
            }
            String currentUid = UserIdMap.getCurrentUid();
            RuntimeInfo runtimeInfo = RuntimeInfo.getInstance();
            if (!currentUid.equals(UserIdMap.getCurrentUid()) || Thread.currentThread().isInterrupted()) {
                return;
            }
            try {
                String strQueryWallet = VideoRewardsRpcCall.queryWallet();
                if (currentUid.equals(UserIdMap.getCurrentUid()) && !Thread.currentThread().isInterrupted()) {
                    if (strQueryWallet != null && !strQueryWallet.isEmpty()) {
                        JSONObject jSONObject = new JSONObject(strQueryWallet);
                        if (jSONObject.optInt("error", 0) == 0 && jSONObject.optBoolean("success", false)) {
                            // 只有真正拿到钱包数据才记节流间隔：原先查询之前就写入，
                            // 一次失败或无响应也要空等整个间隔，表现为该模块长期不执行
                            runtimeInfo.put(NEXT_QUERY, Long.valueOf(System.currentTimeMillis() + (((long) this.intervalHours.getValue().intValue()) * 3600000)));
                            int envelopes = 0;
                            int progressing = 0;
                            int other = 0;
                            int claimed = 0;
                            int pages = 0;
                            boolean hasMore = false;
                            String totalAvailable = jSONObject.optString("totalAvailableAmount", "");
                            String totalAmount = jSONObject.optString("totalAmount", "");
                            String accumulate = jSONObject.optString("totalAccumulateAmount", "");
                            JSONObject pageResp = jSONObject;
                            // 钱包分页：首页沿用 queryWallet，其余页显式带 pageIndex，最多翻 5 页
                            for (int pageIndex = 1; ; pageIndex++) {
                                if (VideoRewardsRequestGate.isStopped()
                                        || !currentUid.equals(UserIdMap.getCurrentUid())
                                        || Thread.currentThread().isInterrupted()) {
                                    return;
                                }
                                JSONArray jSONArrayOptJSONArray = pageResp.optJSONArray("envelopeDetailList");
                                if (jSONArrayOptJSONArray == null) {
                                    Log.record("视频红包钱包查询：响应缺少红包列表，停止解析");
                                    return;
                                }
                                pages++;
                                boolean pageMore = false;
                                for (int i = 0; i < jSONArrayOptJSONArray.length(); i++) {
                                    if (VideoRewardsRequestGate.isStopped()) {
                                        return;
                                    }
                                    JSONObject item = jSONArrayOptJSONArray.optJSONObject(i);
                                    if (item == null) {
                                        continue;
                                    }
                                    pageMore |= item.optBoolean("hasMore", false);
                                    String type = item.optString("type");
                                    JSONArray envList = item.optJSONArray("envelopeVOList");
                                    if (envList == null || envList.length() == 0) {
                                        continue;
                                    }
                                    for (int j = 0; j < envList.length(); j++) {
                                        JSONObject env = envList.optJSONObject(j);
                                        if (env == null) {
                                            other++;
                                            continue;
                                        }
                                        envelopes++;
                                        String status = env.optString(NotificationCompat.CATEGORY_STATUS);
                                        if ("progressing".equals(status)) {
                                            progressing++;
                                            continue;
                                        }
                                        other++;
                                        if (!"radicalRed".equals(type)) {
                                            continue;
                                        }
                                        String rewardParams = env.optString("rewardParams", "");
                                        String activityId = env.optString("activityId", "");
                                        if (rewardParams.isEmpty() || activityId.isEmpty()) {
                                            Log.i("视频红包钱包", "非进行中红包缺少领取参数 type=" + type + " status=" + status
                                                    + " amount=" + env.optString("amount", "") + " progress=" + env.optString("progress", ""));
                                            continue;
                                        }
                                        if (VideoRewardsRequestGate.isStopped()) {
                                            return;
                                        }
                                        String claimRaw = VideoRewardsRpcCall.claimReward(rewardParams, activityId, env.optString("taskType"));
                                        if (claimRaw == null || claimRaw.isEmpty()) {
                                            continue;
                                        }
                                        JSONObject claim = new JSONObject(claimRaw);
                                        if (claim.optInt("error", 0) == 1009 || "访问被拒绝".equals(claim.optString("errorMessage"))) {
                                            runtimeInfo.put(NEXT_QUERY, Long.valueOf(System.currentTimeMillis() + 86400000));
                                            Log.record("视频红包：领取被拒绝，暂停该功能24小时");
                                            return;
                                        }
                                        if (claim.optInt("error", 0) == 0 && claim.optBoolean("success", false)) {
                                            claimed++;
                                            Log.record("视频红包：领取成功[" + claim.optString("amount", "?") + "元]，可用金额["
                                                    + claim.optString("availableAmount", "?") + "元]");
                                        } else {
                                            Log.record("视频红包：领取未成功[" + claim.optString("resultMsg",
                                                    claim.optString("errorMessage", "")) + "]");
                                        }
                                    }
                                }
                                hasMore |= pageMore;
                                if (!pageMore || pageIndex >= 5) {
                                    break;
                                }
                                String nextRaw = VideoRewardsRpcCall.queryWalletPage(pageIndex + 1, 10);
                                if (nextRaw == null || nextRaw.isEmpty()) {
                                    break;
                                }
                                pageResp = new JSONObject(nextRaw);
                                if (pageResp.optInt("error", 0) != 0 || !pageResp.optBoolean("success", false)) {
                                    break;
                                }
                            }
                            Log.record("视频红包钱包查询：红包=" + envelopes + "，进行中=" + progressing + "，其他/可领取=" + other
                                    + "，领取成功=" + claimed + "，页数=" + pages + "，还有分页=" + hasMore
                                    + (totalAvailable.isEmpty() ? "" : "，可用金额=" + totalAvailable + "元")
                                    + (totalAmount.isEmpty() ? "" : "，钱包金额=" + totalAmount + "元")
                                    + (accumulate.isEmpty() ? "" : "，累计=" + accumulate + "元"));
                            if (this.reserve.getValue().booleanValue()) {
                                if (VideoRewardsRequestGate.isStopped()) {
                                    Log.record("视频红包：本轮已熔断，跳过预约");
                                    return;
                                }
                                String strReserve = VideoRewardsRpcCall.reserve();
                                if (strReserve != null && strReserve.contains("\"success\":true")) {
                                    runtimeInfo.put("VideoRewards.reserveAttempt", Long.valueOf(System.currentTimeMillis()));
                                    Log.record("视频红包：预约接口返回成功");
                                    return;
                                } else {
                                    Log.record("视频红包：预约接口未明确成功，本轮不重试");
                                    return;
                                }
                            }
                            return;
                        }
                        if (jSONObject.optInt("error", 0) == 1009) {
                            runtimeInfo.put(NEXT_QUERY, Long.valueOf(System.currentTimeMillis() + 86400000));
                            Log.record("视频红包钱包查询：访问被拒绝，暂停该功能24小时");
                            return;
                        } else {
                            Log.record("视频红包钱包查询：接口未返回成功，本轮结束");
                            return;
                        }
                    }
                    Log.record("视频红包钱包查询：无响应，本轮结束");
                }
            } catch (Exception e) {
                Log.record("视频红包钱包查询异常：" + e.getClass().getSimpleName());
            }
        }
    }
}
