package io.github.daqinshihuang.sesame.entity;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

import io.github.daqinshihuang.sesame.util.FileUtil;
import io.github.daqinshihuang.sesame.util.StringUtil;

/**
 * 预演模式下保存的「待删除好友」条目，读取自 friendCleanup.json 的 pending 数组。
 */
public class FriendCleanupPending {

    public String userId = "";
    public String name = "";
    public String displayName = "";
    public String reasons = "";
    public int totalEnergy = -1;
    public int weekGet;
    public long shieldRemainMs;
    public long time;

    public static List<FriendCleanupPending> getList() {
        return getList(FileUtil.getCurrentDataUserId());
    }

    public static List<FriendCleanupPending> getList(String accountUid) {
        try {
            return readList(accountUid);
        } catch (Throwable ignored) {
            // 文件损坏/尚未预演时按空列表处理（兼容既有调用方）
            return new ArrayList<>();
        }
    }

    /** 读取待删除名单：文件不存在或空内容返回空列表，格式损坏或读盘异常抛出给调用方。 */
    public static List<FriendCleanupPending> readList(String accountUid) throws Exception {
        List<FriendCleanupPending> list = new ArrayList<>();
        String body = FileUtil.readFromFile(FileUtil.getFriendCleanupFile(accountUid));
        if (StringUtil.isEmpty(body)) {
            return list;
        }
        JSONArray array = new JSONObject(body).optJSONArray("pending");
        if (array == null) {
            return list;
        }
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) {
                continue;
            }
            FriendCleanupPending pending = new FriendCleanupPending();
            pending.userId = item.optString("userId", "");
            pending.name = item.optString("name", pending.userId);
            pending.displayName = item.optString("displayName", pending.name + "（待删除）");
            pending.reasons = item.optString("reasons", "");
            pending.totalEnergy = item.optInt("totalEnergy", -1);
            pending.weekGet = item.optInt("weekGet", 0);
            pending.shieldRemainMs = item.optLong("shieldRemainMs", 0);
            pending.time = item.optLong("time", 0);
            list.add(pending);
        }
        return list;
    }

    /** 删除成功后从待删除名单移除，避免页面继续显示已删好友 */
    public static boolean remove(String userId) {
        return remove(FileUtil.getCurrentDataUserId(), userId);
    }

    /** 从待删除名单移除并写盘；返回是否真正写入成功，供调用方提示失败。 */
    public static boolean remove(String accountUid, String userId) {
        try {
            String body = FileUtil.readFromFile(FileUtil.getFriendCleanupFile(accountUid));
            if (StringUtil.isEmpty(body)) {
                return false;
            }
            JSONObject root = new JSONObject(body);
            JSONArray array = root.optJSONArray("pending");
            if (array == null) {
                return false;
            }
            JSONArray remain = new JSONArray();
            boolean changed = false;
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item != null && userId.equals(item.optString("userId", ""))) {
                    changed = true;
                    continue;
                }
                if (item != null) {
                    remain.put(item);
                }
            }
            if (changed) {
                root.put("pending", remain);
                return FileUtil.write2File(root.toString(), FileUtil.getFriendCleanupFile(accountUid));
            }
        } catch (Throwable ignored) {
        }
        return false;
    }
}
