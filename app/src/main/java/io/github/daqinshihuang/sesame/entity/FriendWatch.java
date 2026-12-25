package io.github.daqinshihuang.sesame.entity;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import io.github.daqinshihuang.sesame.util.*;
import io.github.daqinshihuang.sesame.util.idMap.UserIdMap;
import io.github.daqinshihuang.sesame.ui.settings.WriteResultPolicy;

import java.io.File;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * @author Constanline
 * @since 2023/08/08
 */
public class FriendWatch extends IdAndName {

    private static final String TAG = FriendWatch.class.getSimpleName();
    private static final String META_LAST_COLLECT_WEEK = "__lastCollectWeek";

    /**
     * friendWatch.json 的内存缓存（按账号隔离）。
     * <p>收能量时每个好友都会调用 {@link #friendWatch}，若每次都整份读写文件（主+备两份），
     * 一轮下来就是几百次创建/rename 的 IO 风暴，会把支付宝主线程读 H5 资源的请求堵在 IO 队列，
     * 表现为「打开森林卡成一张背景图」。缓存后 {@link #readJo} 只在首次解析一次，
     * 写盘改为标记脏数据、由 {@link #writerLoop()} 后台线程防抖合并写入，
     * 任务结束时 {@link #save()} 同步 {@link #flush()} 一次保证落盘。
     */
    private static final Map<String, JSONObject> sCache = new HashMap<>();
    /** 缓存已改动、尚未落盘的账号 */
    private static final Set<String> sDirty = new HashSet<>();
    private static volatile boolean sWriterStarted = false;
    /** 合并写盘的防抖窗口：窗口内连续的多次改动只落一次盘 */
    private static final long WRITE_DEBOUNCE_MILLIS = 1200L;

    private String startTime;

    /** 首次统计时间；旧数据只有日期字符串时按当天 0 点恢复。 */
    private long startTimeMillis;

    private int allGet;

    private int weekGet;

    private int dayGet;

    private int monthGet;

    /** 好友总能量，-1 表示尚未从能量榜获取。 */
    private int totalEnergy = -1;

    public String headImageUrl;

    /* 标题行(头像右侧第一行): 用户名|真实姓名(登录名), 与"不收取能量"列表的fullName同格式; 无好友表数据时回退纯用户名 */
    public String titleText;

    public String bodyText;

    public boolean delete;

    public FriendWatch(String id, String name) {
        this.id = id;
        this.name = name;
    }

    public String getStartTime() {
        return startTime;
    }

    public long getStartTimeMillis() {
        return startTimeMillis;
    }

    public int getTotalEnergy() {
        return totalEnergy;
    }

    public int getAllGet() {
        return allGet;
    }

    public int getWeekGet() {
        return weekGet;
    }

    public int getDayGet() {
        return dayGet;
    }

    public int getMonthGet() {
        return monthGet;
    }

    @Override
    public int compareTo(IdAndName o) {
        FriendWatch another = (FriendWatch) o;
        if (this.weekGet > another.weekGet) {
            return -1;
        } else if (this.weekGet < another.weekGet) {
            return 1;
        }
        return super.compareTo(o);
    }

    /**
     * 解析指定账号的统计文件; 按账号分目录读取。
     * 账号文件缺失时先尝试从旧版全局统计迁移一次（见 {@link #migrateLegacyGlobal}），
     * 否则升级后历史累计会变成孤儿文件、日收/周收从零开始，清理规则一周内全部静默。
     * 文件损坏时自动用同目录的 friendWatch.json.bak 恢复, 避免被当成空统计覆盖清零
     */
    private static JSONObject readJo(String userId) {
        synchronized (FriendWatch.class) {
            JSONObject cached = sCache.get(userId);
            if (cached != null) {
                return cached;
            }
        }
        JSONObject jo = loadFromDisk(userId);
        synchronized (FriendWatch.class) {
            JSONObject existing = sCache.get(userId);
            if (existing != null) {
                return existing;
            }
            sCache.put(userId, jo);
            return jo;
        }
    }

    /** 从磁盘加载（含迁移/备份恢复），不触碰内存缓存；由 {@link #readJo} 负责缓存。 */
    private static JSONObject loadFromDisk(String userId) {
        String body = FileUtil.readFromFile(FileUtil.getFriendWatchFile(userId));
        if (StringUtil.isEmpty(body)) {
            JSONObject migrated = migrateLegacyGlobal(userId);
            return migrated != null ? migrated : new JSONObject();
        }
        try {
            return migrateLegacyWeekKeys(userId, new JSONObject(body));
        } catch (JSONException e) {
            Log.printStackTrace(e);
            JSONObject restored = restoreFromBak(userId);
            return restored != null
                    ? migrateLegacyWeekKeys(userId, restored, getBakFile(userId).lastModified())
                    : new JSONObject();
        }
    }

    /**
     * 旧版本把好友统计写在全局 {@code friendWatch.json}（未按账号隔离）。改成按账号分目录后，
     * 老用户的历史累计成了没人读的孤儿文件，条目重新建立 → 跟踪天数从升级当天算起，
     * 日均/周偷取规则在满 7 天前全部静默（表现就是「只能筛出有保护罩的好友」）。
     * <p>只在「本账号统计文件不存在」时迁移一次：补 {@code weekKey}（取旧文件所属周）与
     * {@code startTimeMillis}（由 startTime 字符串还原），成功后把旧文件改名 .migrated，
     * 避免多账号重复认领同一份数据。
     *
     * @return 迁移后的统计对象；无需迁移或迁移失败返回 null
     */
    private static JSONObject migrateLegacyGlobal(String userId) {
        if (StringUtil.isEmpty(userId)) {
            return null;
        }
        try {
            if (FileUtil.getFriendWatchFile(userId).exists()) {
                return null;
            }
            File legacy = FileUtil.getFriendWatchFile();
            if (!legacy.exists()) {
                return null;
            }
            String body = FileUtil.readFromFile(legacy);
            if (StringUtil.isEmpty(body)) {
                return null;
            }
            JSONObject jo = new JSONObject(body);
            String fileWeek = getWeekKey(legacy.lastModified());
            int migrated = 0;
            Iterator<String> ids = jo.keys();
            while (ids.hasNext()) {
                String id = ids.next();
                if (id.startsWith("__")) {
                    continue;
                }
                JSONObject friend = jo.optJSONObject(id);
                if (friend == null) {
                    continue;
                }
                if (StringUtil.isEmpty(friend.optString("weekKey", ""))) {
                    friend.put("weekKey", fileWeek);
                }
                if (friend.optLong("startTimeMillis", 0L) <= 0) {
                    long start = parseStartMillis(friend.optString("startTime", ""));
                    if (start > 0) {
                        friend.put("startTimeMillis", start);
                    }
                }
                jo.put(id, friend);
                migrated++;
            }
            if (migrated <= 0) {
                return null;
            }
            if (!writeJoSync(userId, jo)) {
                return null;
            }
            // 改名失败不影响正确性：下次进到这里 target 已存在会直接短路
            File done = new File(legacy.getParentFile(), legacy.getName() + ".migrated");
            legacy.renameTo(done);
            Log.i(TAG, "已迁移旧版好友统计到账号目录: " + userId + "，条目" + migrated + "个");
            return jo;
        } catch (Throwable t) {
            Log.err(TAG, "migrateLegacyGlobal err:", t);
            return null;
        }
    }

    /* 统计文件备份路径: 与 friendWatch.json 同目录 */
    private static File getBakFile(String userId) {
        return new File(FileUtil.getFriendWatchFile(userId).getParentFile(), "friendWatch.json.bak");
    }

    /* 从备份恢复统计文件: 备份可用时回写主文件并返回, 否则返回 null */
    private static JSONObject restoreFromBak(String userId) {
        try {
            String body = FileUtil.readFromFile(getBakFile(userId));
            if (StringUtil.isEmpty(body)) {
                return null;
            }
            JSONObject jo = new JSONObject(body);
            Log.i(TAG, "统计文件损坏, 已用备份恢复: " + userId);
            if (!WriteResultPolicy.isSaved(FileUtil.write2File(jo.toString(), FileUtil.getFriendWatchFile(userId)))) {
                Log.err(TAG, WriteResultPolicy.failedText("好友关注统计备份恢复"));
            }
            return jo;
        } catch (Throwable th) {
            Log.printStackTrace(TAG, th);
            return null;
        }
    }

    /* 写主文件后同步写备份, 主文件损坏时可回退。
     * 热路径（收能量每好友一次）只更新内存缓存并标记脏数据，由后台线程合并落盘；
     * 真正的磁盘写在 {@link #writeJoSync} / {@link #writeBodySync}。 */
    private static boolean writeJo(String userId, JSONObject jo) {
        synchronized (FriendWatch.class) {
            sCache.put(userId, jo);
            markDirty(userId);
        }
        return true;
    }

    /** 同步把缓存内容落到磁盘（主+备）。迁移 / {@link #flush} 走这里，保证改名前已落盘。 */
    private static boolean writeJoSync(String userId, JSONObject jo) {
        String body;
        synchronized (FriendWatch.class) {
            sCache.put(userId, jo);
            body = jo.toString();
        }
        return writeBodySync(userId, body);
    }

    private static boolean writeBodySync(String userId, String body) {
        boolean mainWritten = FileUtil.write2File(body, FileUtil.getFriendWatchFile(userId));
        boolean backupWritten = FileUtil.write2File(body, getBakFile(userId));
        return mainWritten && backupWritten;
    }

    /** 标记某账号的缓存已改动，唤醒后台写线程合并落盘。调用方必须已持有 FriendWatch.class 锁。 */
    private static void markDirty(String userId) {
        sDirty.add(userId);
        ensureWriterStarted();
        FriendWatch.class.notifyAll();
    }

    private static void ensureWriterStarted() {
        if (sWriterStarted) {
            return;
        }
        synchronized (FriendWatch.class) {
            if (sWriterStarted) {
                return;
            }
            Thread t = new Thread(FriendWatch::writerLoop, "Sesame-FW-Writer");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            t.start();
            sWriterStarted = true;
        }
    }

    private static void writerLoop() {
        while (true) {
            try {
                Set<String> toWrite;
                synchronized (FriendWatch.class) {
                    while (sDirty.isEmpty()) {
                        FriendWatch.class.wait();
                    }
                    // 防抖：合并短时间内连续的改动，一轮收能量只落盘一两次
                    FriendWatch.class.wait(WRITE_DEBOUNCE_MILLIS);
                    if (sDirty.isEmpty()) {
                        continue;
                    }
                    toWrite = new HashSet<>(sDirty);
                    sDirty.clear();
                }
                for (String uid : toWrite) {
                    String body;
                    synchronized (FriendWatch.class) {
                        JSONObject jo = sCache.get(uid);
                        body = jo == null ? null : jo.toString();
                    }
                    if (body == null) {
                        continue;
                    }
                    if (!writeBodySync(uid, body)) {
                        synchronized (FriendWatch.class) {
                            sDirty.add(uid);
                        }
                    }
                }
            } catch (InterruptedException ie) {
                return;
            } catch (Throwable t) {
                Log.err(TAG, "friendWatch writer err:", t);
            }
        }
    }

    /** 同步把所有脏数据落盘，供 {@link #save()} 在任务结束时调用，避免进程被杀丢数据。 */
    public static void flush() {
        Set<String> toWrite;
        synchronized (FriendWatch.class) {
            if (sDirty.isEmpty()) {
                return;
            }
            toWrite = new HashSet<>(sDirty);
            sDirty.clear();
        }
        for (String uid : toWrite) {
            String body;
            synchronized (FriendWatch.class) {
                JSONObject jo = sCache.get(uid);
                body = jo == null ? null : jo.toString();
            }
            if (body == null) {
                continue;
            }
            if (!writeBodySync(uid, body)) {
                synchronized (FriendWatch.class) {
                    sDirty.add(uid);
                }
            }
        }
    }

    /** 旧条目首次读取时认领原文件所属周，避免迁移写盘把上周数据伪装成本周数据。 */
    private static JSONObject migrateLegacyWeekKeys(String userId, JSONObject jo) {
        return migrateLegacyWeekKeys(userId, jo, FileUtil.getFriendWatchFile(userId).lastModified());
    }

    private static JSONObject migrateLegacyWeekKeys(String userId, JSONObject jo, long sourceLastModified) {
        try {
            String fileWeek = getWeekKey(sourceLastModified);
            if (StringUtil.isEmpty(fileWeek)) {
                return jo;
            }
            boolean changed = false;
            Iterator<String> ids = jo.keys();
            while (ids.hasNext()) {
                String id = ids.next();
                if (id.startsWith("__")) {
                    continue;
                }
                JSONObject friend = jo.optJSONObject(id);
                if (friend != null && StringUtil.isEmpty(friend.optString("weekKey", ""))) {
                    friend.put("weekKey", fileWeek);
                    changed = true;
                }
            }
            if (changed) {
                writeJo(userId, jo);
            }
        } catch (Throwable t) {
            Log.err(TAG, "migrate friend watch week keys err:", t);
        }
        return jo;
    }

    /** 兼容旧调用方：未传 name 时回退好友表查询（等价于 friendWatch(id, collectedEnergy, null)） */
    public static void friendWatch(String id, int collectedEnergy) {
        friendWatch(id, collectedEnergy, null);
    }

    /**
     * 累计好友统计; name由调用方按来源算好传入(好友=UserIdMap昵称, PK森友=displayName(PK森友)), 为空时回退好友表查询
     */
    public static void friendWatch(String id, int collectedEnergy, String name) {
        try {
            String userId = UserIdMap.getCurrentUid();
            if (StringUtil.isEmpty(userId)) {
                Log.i(TAG, "friendWatch skip: currentUid为空");
                return;
            }
            JSONObject joFriendWatch = readJo(userId);
            //调用方未传名字时回退好友表查询(好友表未加载或已删好友时getMaskName返回null, getShowName兜底返回ID)
            if (StringUtil.isEmpty(name)) {
                name = UserIdMap.getMaskName(id);
                if (StringUtil.isEmpty(name)) {
                    name = UserIdMap.getShowName(id);
                }
            }
            JSONObject joSingle = joFriendWatch.optJSONObject(id);
            if (joSingle == null) {
                joSingle = new JSONObject();
                joSingle.put("name", name);
                joSingle.put("allGet", 0);
                joSingle.put("startTime", TimeUtil.getDateStr());
                joSingle.put("startTimeMillis", System.currentTimeMillis());
            } else if (StringUtil.isEmpty(joSingle.optString("name"))) {
                //条目已存在但名字缺失(历史null写入), 补名
                joSingle.put("name", name);
            }
            String thisWeek = getWeekKey();
            String entryWeek = joSingle.optString("weekKey",
                    getWeekKey(FileUtil.getFriendWatchFile(userId).lastModified()));
            if (!thisWeek.equals(entryWeek)) {
                joSingle.put("weekGet", 0);
            }
            joSingle.put("weekKey", thisWeek);
            joFriendWatch.put(META_LAST_COLLECT_WEEK, thisWeek);
            joSingle.put("dayGet", joSingle.optInt("dayGet", 0) + collectedEnergy);
            joSingle.put("weekGet", joSingle.optInt("weekGet", 0) + collectedEnergy);
            joSingle.put("monthGet", joSingle.optInt("monthGet", 0) + collectedEnergy);
            joSingle.put("allGet", joSingle.optInt("allGet", 0) + collectedEnergy);
            joFriendWatch.put(id, joSingle);
            writeJo(userId, joFriendWatch);
        } catch (Throwable th) {
            Log.err(TAG, "friendWatch err:", th);
        }
    }

    /**
     * 累计被水/浇水次数; watered=true记录好友浇我(被水), false记录我浇好友(浇水)
     */
    public static void waterFriendWatch(String id, boolean watered) {
        try {
            String userId = UserIdMap.getCurrentUid();
            if (StringUtil.isEmpty(userId)) {
                Log.i(TAG, "waterFriendWatch skip: currentUid为空");
                return;
            }
            JSONObject joFriendWatch = readJo(userId);
            JSONObject joSingle = joFriendWatch.optJSONObject(id);
            if (joSingle == null) {
                //未偷过该好友能量也可能有浇水往来, 新建条目
                joSingle = new JSONObject();
                joSingle.put("name", resolveName(id));
                joSingle.put("allGet", 0);
                joSingle.put("startTime", TimeUtil.getDateStr());
                joSingle.put("startTimeMillis", System.currentTimeMillis());
                joSingle.put("weekKey", getWeekKey());
            }
            String field = watered ? "wateredCount" : "wateringCount";
            joSingle.put(field, joSingle.optInt(field, 0) + 1);
            joFriendWatch.put(id, joSingle);
            writeJo(userId, joFriendWatch);
        } catch (Throwable th) {
            Log.err(TAG, "waterFriendWatch err:", th);
        }
    }

    public static synchronized void save() {
        // 内存缓存里的改动在任务结束时一次性落盘；平时由后台线程合并写入
        flush();
    }

    /* 从能量榜响应全量写入好友ta的总能量: 已有条目更新, 未统计的新建条目并尽量回填用户名, 返回写入条数 */
    public static int updateEnergySummation(JSONObject friendsObject) {
        return updateEnergySummation(UserIdMap.getCurrentUid(), friendsObject);
    }

    public static synchronized int updateEnergySummation(String accountUid, JSONObject friendsObject) {
        if (StringUtil.isEmpty(accountUid) || friendsObject == null) {
            return 0;
        }
        int count = 0;
        try {
            JSONObject joFriendWatch = readJo(accountUid);
            boolean changed = false;
            String[] rankingKeys = {"friendRanking", "totalDatas"};
            for (String key : rankingKeys) {
                JSONArray ranking = friendsObject.optJSONArray(key);
                if (ranking == null) {
                    continue;
                }
                for (int i = 0; i < ranking.length(); i++) {
                    JSONObject item = ranking.optJSONObject(i);
                    if (item == null || !item.has("energySummation")) {
                        continue;
                    }
                    String fid = item.optString("userId", "");
                    int energy = item.optInt("energySummation", -1);
                    if (fid.isEmpty() || energy < 0) {
                        continue;
                    }
                    JSONObject friend = joFriendWatch.optJSONObject(fid);
                    String rankName = rankName(item);
                    if (friend == null) {
                        // 新条目: 只记名字与总能量。
                        // ⚠ 不能写 startTime/startTimeMillis/weekKey：能量榜是全员快照，
                        // 一旦据此补出「开始统计」和「本周」标记，日均/周偷取会把从没被偷过的
                        // 好友全部按 0g 判定（上游注释里明确踩过这个坑）。
                        friend = new JSONObject();
                        friend.put("name", StringUtil.isEmpty(rankName) ? resolveName(fid) : rankName);
                        friend.put("dayGet", 0);
                        friend.put("weekGet", 0);
                        friend.put("monthGet", 0);
                        friend.put("allGet", 0);
                        joFriendWatch.put(fid, friend);
                    } else if (StringUtil.isEmpty(friend.optString("name"))) {
                        //历史无名条目顺带补名：优先用能量榜自带的昵称，其次查好友表
                        String filled = StringUtil.isEmpty(rankName) ? resolveName(fid) : rankName;
                        if (!StringUtil.isEmpty(filled)) {
                            friend.put("name", filled);
                        }
                    }
                    friend.put("totalEnergy", energy);
                    changed = true;
                    count++;
                }
            }
            if (changed) {
                writeJo(accountUid, joFriendWatch);
            }
        } catch (Throwable t) {
            Log.err(TAG, "updateEnergySummation err:", t);
        }
        return count;
    }

    /**
     * 能量榜里的昵称字段：不同版本字段名不同，取到哪个算哪个。
     * <p>好友表还没同步时 {@link #resolveName} 查不到人，只能靠榜单自带的昵称兜底。
     */
    private static String rankName(JSONObject item) {
        if (item == null) {
            return "";
        }
        for (String key : new String[]{"displayName", "name", "userName", "nickName", "maskedName"}) {
            String v = item.optString(key, "");
            if (!StringUtil.isEmpty(v)) {
                return v;
            }
        }
        return "";
    }

    /**
     * 给统计文件里的「无名单条」补名。
     * <p>榜单先于好友表写入时名字是空的，页面只能显示一串数字 ID；
     * 好友表同步完成后调用本方法，把能查到的名字补回去并落盘。
     */
    public static synchronized int backfillNames(String accountUid) {
        if (StringUtil.isEmpty(accountUid)) {
            return 0;
        }
        try {
            JSONObject joFriendWatch = readJo(accountUid);
            if (joFriendWatch.length() == 0) {
                return 0;
            }
            int fixed = 0;
            Iterator<String> ids = joFriendWatch.keys();
            while (ids.hasNext()) {
                String id = ids.next();
                if (id.startsWith("__")) {
                    continue;
                }
                JSONObject friend = joFriendWatch.optJSONObject(id);
                if (friend == null) {
                    continue;
                }
                String name = friend.optString("name", "");
                // 空名、或名字退化成 ID 本身，都算没有名字
                if (!StringUtil.isEmpty(name) && !name.equals(id)) {
                    continue;
                }
                String resolved = resolveName(id);
                if (!StringUtil.isEmpty(resolved) && !resolved.equals(id)) {
                    friend.put("name", resolved);
                    fixed++;
                }
            }
            if (fixed > 0) {
                writeJo(accountUid, joFriendWatch);
            }
            return fixed;
        } catch (Throwable t) {
            Log.err(TAG, "backfillNames err:", t);
        }
        return 0;
    }

    private static String resolveName(String id) {
        String name = UserIdMap.getMaskName(id);
        if (StringUtil.isEmpty(name)) {
            name = UserIdMap.getShowName(id);
        }
        return name;
    }

    public static void updateDay() {
        String userId = UserIdMap.getCurrentUid();
        if (StringUtil.isEmpty(userId)) {
            return;
        }
        long last = FileUtil.getFriendWatchFile(userId).lastModified();
        if (last == 0L) {
            // 统计文件不存在, 不创建空文件, 避免把空对象当成有效统计
            return;
        }
        Calendar cNow = Calendar.getInstance();
        boolean newDay;
        boolean newMonth;
        Calendar cLast = Calendar.getInstance();
        cLast.setTimeInMillis(last);
        newDay = cLast.get(Calendar.DAY_OF_YEAR) != cNow.get(Calendar.DAY_OF_YEAR)
                || cLast.get(Calendar.YEAR) != cNow.get(Calendar.YEAR);
        newMonth = cLast.get(Calendar.MONTH) != cNow.get(Calendar.MONTH)
                || cLast.get(Calendar.YEAR) != cNow.get(Calendar.YEAR);
        if (!newDay) {
            return;
        }
        // 周口径按 ISO 周键滚动，跨周未在周一运行也不会把上周数据带过来。
        String currentWeek = getWeekKey();
        String fileWeek = getWeekKey(last);
        try {
            JSONObject joFriendWatch = readJo(userId);
            if (joFriendWatch == null || joFriendWatch.length() == 0) {
                // 读取失败或文件为空: 绝不写回空对象, 避免好友统计被清零
                Log.error(TAG, "updateDay skip: 统计文件为空或读取失败, 不写回空数据");
                return;
            }
            String dateStr = TimeUtil.getDateStr();
            Iterator<String> ids = joFriendWatch.keys();
            while (ids.hasNext()) {
                String id = ids.next();
                if (id.startsWith("__")) {
                    continue;
                }
                JSONObject joSingle = joFriendWatch.optJSONObject(id);
                if (joSingle == null) {
                    continue;
                }
                joSingle.put("dayGet", 0);
                if (!currentWeek.equals(joSingle.optString("weekKey", fileWeek))) {
                    joSingle.put("weekGet", 0);
                }
                joSingle.put("weekKey", currentWeek);
                if (newMonth) {
                    joSingle.put("monthGet", 0);
                }
                if (!joSingle.has("startTime")) {
                    joSingle.put("startTime", dateStr);
                }
                joFriendWatch.put(id, joSingle);
            }
            writeJo(userId, joFriendWatch);
        } catch (Throwable th) {
            Log.err(TAG, "friendWatchNewWeek err:", th);
        }
    }

    public static synchronized Boolean load() {
        //数据已改为按账号实时读写文件, 无需内存预载
        return true;
    }

    public static synchronized void unload() {
        //数据已改为按账号实时读写文件, 无内存态需清理
    }

    /**
     * 读取指定账号的好友统计列表; userId为空返回空列表
     */
    /** 兼容旧调用方：取当前账号的好友统计，等价于 getList(UserIdMap.getCurrentUid()) */
    public static List<FriendWatch> getList() {
        return getList(UserIdMap.getCurrentUid());
    }

    public synchronized static List<FriendWatch> getList(String userId) {
        ArrayList<FriendWatch> list = new ArrayList<>();
        if (StringUtil.isEmpty(userId)) {
            userId = resolveAvailableUserId();
        }
        try {
            // 认不出账号时 readJo 走 default 目录，旧版全局统计由 migrateLegacyGlobal 认领，
            // 不会出现「文件明明有、页面全空」。
            JSONObject joFriendWatch = readJo(userId);
            /*
             * 当前账号还没有统计文件时的兜底：统计只由「跑过收能量的账号」写出，
             * 如果 UI 进程认出的账号刚切过来、还没跑过森林，这里会读到空对象，
             * 页面就成了全空——而同一台设备上其它账号其实有数据。
             * 这种情况退回到最近写入过统计的账号，保证页面至少有内容可看。
             */
            if (joFriendWatch.length() == 0 && !FileUtil.getFriendWatchFile(userId).exists()) {
                String fallbackUid = resolveAvailableUserId();
                if (!StringUtil.isEmpty(fallbackUid) && !fallbackUid.equals(userId)) {
                    userId = fallbackUid;
                    joFriendWatch = readJo(userId);
                }
            }
            //加载该账号好友表用于昵称回填(不影响其他账号, load为按userId读文件)
            UserIdMap.load(userId);
            Iterator<String> ids = joFriendWatch.keys();
            String currentWeek = getWeekKey();
            String fileWeek = getWeekKey(FileUtil.getFriendWatchFile(userId).lastModified());
            boolean needSave = false;
            while (ids.hasNext()) {
                String id = ids.next();
                if (id.startsWith("__")) {
                    continue;
                }
                JSONObject friend = joFriendWatch.optJSONObject(id);
                if (friend == null) {
                    friend = new JSONObject();
                }
                String name = friend.optString("name");
                if (StringUtil.isEmpty(name)) {
                    //历史条目名字缺失, 查该账号好友表回填并落盘; 查不到(已删好友)兜底显示ID
                    name = UserIdMap.getMaskName(id);
                    if (StringUtil.isEmpty(name)) {
                        name = UserIdMap.getShowName(id);
                    }
                    // 名字查不到时用 ID 顶上：留空会被页面按「无名条目」整行过滤掉，
                    // 表现就是文件里有几百条、列表却是空的
                    if (StringUtil.isEmpty(name)) {
                        name = id;
                    }
                    try {
                        friend.put("name", name);
                        needSave = true;
                    } catch (Throwable ignored) {
                    }
                }
                FriendWatch friendWatch = new FriendWatch(id, name);
                friendWatch.startTime = friend.optString("startTime", "无");
                friendWatch.startTimeMillis = friend.optLong("startTimeMillis", 0L);
                if (friendWatch.startTimeMillis <= 0) {
                    friendWatch.startTimeMillis = parseStartMillis(friendWatch.startTime);
                }
                friendWatch.totalEnergy = friend.optInt("totalEnergy", -1);
                friendWatch.dayGet = friend.optInt("dayGet", 0);
                friendWatch.weekGet = currentWeek.equals(friend.optString("weekKey", fileWeek))
                        ? friend.optInt("weekGet", 0) : 0;
                friendWatch.monthGet = friend.optInt("monthGet", 0);
                friendWatch.allGet = friend.optInt("allGet", 0);
                //name保持纯用户名(头像右侧第一行+搜索用), 统计内容放bodyText
                String showText = "开始统计时间:" + friendWatch.startTime
                        + "\n日收:" + friendWatch.dayGet + " 周收:" + friendWatch.weekGet
                        + "\n月收:" + friendWatch.monthGet + " 总收:" + friendWatch.allGet;
                //被水次数(wateredCount)/浇水次数(wateringCount), 与Statistics的WATEREDCOUNT/WATERINGCOUNT同口径
                showText = showText + "\n被水次数:" + friend.optInt("wateredCount", 0)
                        + " 浇水次数:" + friend.optInt("wateringCount", 0);
                if (friend.has("totalEnergy")) {
                    //ta的总能量: 每日一次从能量榜更新, 单独一行显示
                    showText = showText + "\nta的总能量:" + friend.optInt("totalEnergy");
                }
                UserEntity userEntity = UserIdMap.get(id);
                if (userEntity != null) {
                    //标题行与"不收取能量"列表一致: 用户名|真实姓名(登录名)
                    friendWatch.titleText = userEntity.getFullName();
                    //更改时间(extVersion)/成为好友时间(version)为毫秒时间戳, 单删(isDelete)为true时标记
                    java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault());
                    if (userEntity.getRegisterTime() != null && userEntity.getRegisterTime() > 0) {
                        showText = showText + "\n更改时间:" + sdf.format(new java.util.Date(userEntity.getRegisterTime()));
                    }
                    if (userEntity.getFriendTime() != null && userEntity.getFriendTime() > 0) {
                        showText = showText + " 成为好友:" + sdf.format(new java.util.Date(userEntity.getFriendTime()));
                    }
                    if (Boolean.TRUE.equals(userEntity.getIsDelete())) {
                        friendWatch.delete = true;
                    }
                    friendWatch.headImageUrl = userEntity.getHeadImageUrl();
                    //新UI列表图标取好友头像
                    friendWatch.icon = userEntity.getHeadImageUrl();
                }
                //条目正文上下各空一行, 分割线两侧留空
                friendWatch.bodyText = "\n" + showText + "\n";
                joFriendWatch.put(id, friend);
                list.add(friendWatch);
            }
            if (needSave) {
                //补名后的数据回写文件, 下次直接读取
                writeJo(userId, joFriendWatch);
            }
            //按总收>月收>周收>日收降序排列
            Collections.sort(list, (o1, o2) -> {
                if (o1.allGet != o2.allGet) {
                    return o2.allGet - o1.allGet;
                }
                if (o1.monthGet != o2.monthGet) {
                    return o2.monthGet - o1.monthGet;
                }
                if (o1.weekGet != o2.weekGet) {
                    return o2.weekGet - o1.weekGet;
                }
                return o2.dayGet - o1.dayGet;
            });
        } catch (Throwable t) {
            Log.err(TAG, "FriendWatch getList: ", t);
        }
        return list;
    }

    /** 删除好友后同步移除当前账号的统计记录。 */
    public static void remove(String id) {
        remove(UserIdMap.getCurrentUid(), id);
    }

    public static synchronized void remove(String accountUid, String id) {
        if (StringUtil.isEmpty(accountUid) || StringUtil.isEmpty(id)) {
            return;
        }
        try {
            JSONObject jo = readJo(accountUid);
            if (jo.has(id)) {
                jo.remove(id);
                writeJo(accountUid, jo);
            }
        } catch (Throwable t) {
            Log.err(TAG, "remove friend watch err:", t);
        }
    }

    /** 本周是否有可用于清理判断的统计；条目跟踪不足 1 天（或时间未知）时视为不可用。 */
    public static boolean hasWeekData() {
        return hasWeekData(UserIdMap.getCurrentUid());
    }

    public synchronized static boolean hasWeekData(String accountUid) {
        if (StringUtil.isEmpty(accountUid)) {
            return false;
        }
        try {
            JSONObject jo = readJo(accountUid);
            String currentWeek = getWeekKey();
            if (currentWeek.equals(jo.optString(META_LAST_COLLECT_WEEK, ""))) {
                return true;
            }
            String fileWeek = getWeekKey(FileUtil.getFriendWatchFile(accountUid).lastModified());
            Iterator<String> ids = jo.keys();
            while (ids.hasNext()) {
                String id = ids.next();
                if (id.startsWith("__")) {
                    continue;
                }
                JSONObject friend = jo.optJSONObject(id);
                if (friend == null || !currentWeek.equals(friend.optString("weekKey", fileWeek))) {
                    continue;
                }
                if (friend.optInt("weekGet", 0) > 0) {
                    return true;
                }
                // 全周没有任何正数收取也是有效结果，不能误判成“本周无数据”而跳过清理。
                // 只要该条目已跟踪满 1 天（数据来源可信），本周零记录就按真实的 0 参与判定；
                // 只有 startTime 完全未知（新装/迁移前无时间戳）时才视为数据不可用。
                long startTimeMillis = friend.optLong("startTimeMillis", 0L);
                if (startTimeMillis <= 0) {
                    startTimeMillis = parseStartMillis(friend.optString("startTime", ""));
                }
                if (startTimeMillis > 0
                        && System.currentTimeMillis() - startTimeMillis >= 86400_000L) {
                    return true;
                }
            }
        } catch (Throwable t) {
            Log.err(TAG, "hasWeekData err:", t);
        }
        return false;
    }

    private static String getWeekKey() {
        return getWeekKey(System.currentTimeMillis());
    }

    private static String getWeekKey(long timeMillis) {
        return timeMillis <= 0 ? "" : TimeUtil.getWeekKey(timeMillis);
    }

    private static long parseStartMillis(String startTime) {
        if (StringUtil.isEmpty(startTime) || "无".equals(startTime)) {
            return 0;
        }
        try {
            java.text.SimpleDateFormat format = new java.text.SimpleDateFormat(
                    "yyyy-MM-dd", java.util.Locale.getDefault());
            format.setLenient(false);
            java.util.Date date = format.parse(startTime.substring(0, Math.min(10, startTime.length())));
            return date == null ? 0 : date.getTime();
        } catch (Throwable ignored) {
            try {
                java.util.Date date = java.text.DateFormat.getDateInstance().parse(startTime);
                return date == null ? 0 : date.getTime();
            } catch (Throwable ignoredAgain) {
                return 0;
            }
        }
    }

    /**
     * UI 进程可能没有当前账号上下文（例如从“设置 - 功能”直接打开好友统计）。
     * 此时退回存在 friendWatch.json 的账号，避免页面空白、看起来像功能未生效。
     * <p>多账号时取**最近写入**且非空的那份：按目录顺序取第一份会读到长期没跑过的
     * 老账号，表现就是明明在用的账号有数据、页面却是空的。
     */
    private static String resolveAvailableUserId() {
        try {
            java.io.File configDir = new java.io.File(FileUtil.MAIN_DIRECTORY_FILE, "config");
            java.io.File[] accountDirs = configDir.listFiles(java.io.File::isDirectory);
            if (accountDirs != null) {
                java.io.File newest = null;
                java.io.File newestConfig = null;
                for (java.io.File accountDir : accountDirs) {
                    java.io.File file = new java.io.File(accountDir, "friendWatch.json");
                    if (file.isFile() && file.length() > 2) {
                        if (newest == null || file.lastModified() > newest.lastModified()) {
                            newest = file;
                        }
                        continue;
                    }
                    // 这一步只是「认账号」：旧版统计还躺在全局文件里时，账号目录只有配置没有统计，
                    // 之前会直接返回空 uid，旧数据永远没人读，页面表现就是一直空白。
                    java.io.File config = new java.io.File(accountDir, "config_v2.json");
                    if (config.isFile() && (newestConfig == null
                            || config.lastModified() > newestConfig.lastModified())) {
                        newestConfig = config;
                    }
                }
                java.io.File picked = newest != null ? newest : newestConfig;
                if (picked != null && picked.getParentFile() != null) {
                    return picked.getParentFile().getName();
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }
}