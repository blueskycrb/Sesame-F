package io.github.daqinshihuang.sesame.model.task.antForest;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileWriter;
import java.io.InputStreamReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import io.github.daqinshihuang.sesame.data.AppConfig;
import io.github.daqinshihuang.sesame.util.FileUtil;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.MessageUtil;
import io.github.daqinshihuang.sesame.util.StringUtil;
import io.github.daqinshihuang.sesame.util.idMap.UserIdMap;

/**
 * 支付宝侧能量明细日志：分页拉取能量动态，按天写入 LOG 目录的 energy.yyyy-MM-dd.log。
 *
 * <p>移植自 GR AntForestV2.recordEnergyDynamic。行格式与 GR 保持一致，便于互通：
 * 时间 | 能量g | bizType | 说明 | 昵称 | UID。
 *
 * <p>翻页时一旦翻到已写入的记录即停止（接口按时间倒序），写入按"时间+能量+类型+说明"去重。
 */
public final class AntForestEnergyLog {

    private static final String TAG = "AntForestEnergyLog";

    /** 与 FileUtil.clearLog 相同的默认保留天数；实际值读取 F 的全局日志设置。 */
    private static final int DEFAULT_KEEP_DAYS = 3;

    private AntForestEnergyLog() {
    }

    public static void record(String selfId) {
        sync(selfId);
    }

    /**
     * 拉取指定账号的能量到账明细并追加写入 energy 日志，返回本次新增条数。
     * 判重键包含 UID，多账号共用同一日期文件时不会被其他账号的相同流水提前截断。
     */
    public static int sync(String accountUid) {
        int written = 0;
        try {
            int keepDays = getKeepDays();
            long windowStart = getDayStartMillis(-keepDays);
            SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault());
            String currentUid = StringUtil.isEmpty(accountUid) ? UserIdMap.getCurrentUid() : accountUid;
            String currentName = UserIdMap.getShowName(currentUid);
            // 已写入的记录按日期建索引, 一旦翻到该账号已有的记录即可停止(接口按时间倒序返回)
            Map<String, Set<String>> existingKeysByDate = loadExistingEnergyKeys(keepDays, dateFormat);
            List<JSONObject> windowRecords = new ArrayList<>();
            boolean reachedExisting = false;
            long nextId = 0;
            // 放宽页数上限，避免长时间未运行时积压记录被截断
            for (int page = 0; page < 300; page++) {
                if (ForestRequestGate.isStopped()) {
                    break;
                }
                JSONObject jo = new JSONObject(AntForestRpcCall.pagingQueryEnergyRecord(nextId, 15));
                if (!MessageUtil.checkResultCode(TAG, jo)) {
                    break;
                }
                JSONArray records = jo.optJSONArray("records");
                if (records == null) {
                    records = jo.optJSONArray("recordVOList");
                }
                if (records == null) {
                    break;
                }
                boolean hasInWindow = false;
                for (int i = 0; i < records.length(); i++) {
                    if (ForestRequestGate.isStopped()) {
                        break;
                    }
                    JSONObject record = records.optJSONObject(i);
                    if (record == null) {
                        continue;
                    }
                    long bizDate = record.optLong("bizDate");
                    String date = dateFormat.format(new Date(bizDate));
                    Set<String> existingKeys = existingKeysByDate.get(date);
                    if (existingKeys != null
                            && existingKeys.contains(energyRecordKey(record, timeFormat, currentUid))) {
                        reachedExisting = true;
                        break;
                    }
                    if (bizDate >= windowStart) {
                        windowRecords.add(record);
                        hasInWindow = true;
                    }
                }
                if (reachedExisting) {
                    break;
                }
                long newNextId = jo.optLong("nextId");
                if (!jo.optBoolean("hasMore") || newNextId <= 0 || newNextId == nextId || !hasInWindow) {
                    break;
                }
                nextId = newNextId;
            }
            if (windowRecords.isEmpty()) {
                return 0;
            }
            Collections.sort(windowRecords, (a, b) -> Long.compare(a.optLong("bizDate"), b.optLong("bizDate")));
            Map<String, List<String>> linesByDate = new LinkedHashMap<>();
            for (JSONObject record : windowRecords) {
                if (ForestRequestGate.isStopped()) {
                    break;
                }
                String date = dateFormat.format(new Date(record.optLong("bizDate")));
                linesByDate.computeIfAbsent(date, k -> new ArrayList<>())
                        .add(buildEnergyRecordLine(record, timeFormat, currentName, currentUid));
            }
            synchronized (AntForestEnergyLog.class) {
                for (Map.Entry<String, List<String>> entry : linesByDate.entrySet()) {
                    if (ForestRequestGate.isStopped()) {
                        break;
                    }
                    written += appendEnergyRecordLines(entry.getKey(), entry.getValue());
                }
            }
        } catch (Throwable t) {
            Log.err(TAG, "获取能量动态失败:", t);
        }
        return written;
    }

    private static String buildEnergyRecordLine(JSONObject record, SimpleDateFormat timeFormat, String currentName, String currentUid) {
        long bizDate = record.optLong("bizDate");
        double energy = record.optDouble("energy", 0);
        String energyText = energy == Math.floor(energy) ? String.valueOf((long) energy) : String.valueOf(energy);
        String detail = getEnergyRecordDetail(record);
        return (timeFormat.format(new Date(bizDate)) + " | " + energyText + "g | " + record.optString("bizType")
                + (StringUtil.isEmpty(detail) ? "" : " | " + detail)
                + " | " + currentName
                + " | " + currentUid).replace("\r", " ").replace("\n", " ");
    }

    private static String getEnergyRecordDetail(JSONObject record) {
        try {
            JSONObject extendInfo = new JSONObject(record.optString("extendInfo", "{}"));
            String detail = extendInfo.optString("taskTitle");
            if (StringUtil.isEmpty(detail)) {
                detail = extendInfo.optString("subBizType");
            }
            if (StringUtil.isEmpty(detail)) {
                detail = extendInfo.optString("channel");
            }
            return detail;
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static int getKeepDays() {
        try {
            Integer configured = AppConfig.INSTANCE.getLogKeepDays();
            if (configured != null && configured > 0) {
                return configured;
            }
        } catch (Throwable ignored) {
        }
        return DEFAULT_KEEP_DAYS;
    }

    /** 读取保留窗口内各日期 energy 文件已有的记录键, 用于翻页时提前停止和去重 */
    private static Map<String, Set<String>> loadExistingEnergyKeys(int keepDays, SimpleDateFormat dateFormat) {
        Map<String, Set<String>> result = new HashMap<>();
        Calendar calendar = Calendar.getInstance();
        for (int i = 0; i <= keepDays; i++) {
            if (ForestRequestGate.isStopped()) {
                break;
            }
            calendar.setTimeInMillis(System.currentTimeMillis());
            calendar.add(Calendar.DAY_OF_YEAR, -i);
            String date = dateFormat.format(calendar.getTime());
            File logFile = getEnergyRecordLogFile(date);
            if (!logFile.exists()) {
                continue;
            }
            Set<String> keys = new HashSet<>();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(logFile), "UTF-8"))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (ForestRequestGate.isStopped()) {
                        break;
                    }
                    if (!line.trim().isEmpty()) {
                        keys.add(energyRecordKey(line));
                    }
                }
            } catch (Throwable t) {
                Log.printStackTrace(TAG, t);
            }
            result.put(date, keys);
        }
        return result;
    }

    private static String energyRecordKey(JSONObject record, SimpleDateFormat timeFormat, String uid) {
        double energy = record.optDouble("energy", 0);
        String energyText = energy == Math.floor(energy) ? String.valueOf((long) energy) : String.valueOf(energy);
        return timeFormat.format(new Date(record.optLong("bizDate"))) + "|" + energyText + "g|"
                + record.optString("bizType") + "|" + getEnergyRecordDetail(record) + "|" + uid;
    }

    private static long getDayStartMillis(int offsetDays) {
        Calendar calendar = Calendar.getInstance();
        calendar.add(Calendar.DAY_OF_YEAR, offsetDays);
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        return calendar.getTimeInMillis();
    }

    private static File getEnergyRecordLogFile(String date) {
        return new File(FileUtil.LOG_DIRECTORY_FILE, "energy." + date + ".log");
    }

    private static int appendEnergyRecordLines(String date, List<String> lines) {
        File logFile = getEnergyRecordLogFile(date);
        Set<String> existing = new HashSet<>();
        if (logFile.exists()) {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(logFile), "UTF-8"))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (ForestRequestGate.isStopped()) {
                        break;
                    }
                    if (!line.trim().isEmpty()) {
                        existing.add(energyRecordKey(line));
                    }
                }
            } catch (Throwable t) {
                Log.printStackTrace(TAG, t);
            }
        }
        int count = 0;
        try (FileWriter writer = new FileWriter(logFile, true)) {
            for (String line : lines) {
                if (ForestRequestGate.isStopped()) {
                    break;
                }
                if (existing.add(energyRecordKey(line))) {
                    writer.write(line);
                    writer.write("\n");
                    count++;
                }
            }
            writer.flush();
        } catch (Throwable t) {
            Log.err(TAG, "写入能量动态日志失败:", t);
        }
        return count;
    }

    /** 去重键与行格式解耦: 时间(不含日期) + 能量 + 类型 + 说明 + UID，兼容旧行与新行 */
    private static String energyRecordKey(String line) {
        String[] parts = line.split(" \\| ");
        if (parts.length < 4) {
            return line;
        }
        String time = parts[0];
        int space = time.indexOf(' ');
        if (space > 0) {
            time = time.substring(space + 1);
        }
        String uid = parts[parts.length - 1].trim();
        if (uid.startsWith("UID=")) {
            uid = uid.substring(4).trim();
        }
        StringBuilder detail = new StringBuilder();
        for (int i = 3; i < parts.length - 2; i++) {
            if (ForestRequestGate.isStopped()) {
                break;
            }
            if (detail.length() > 0) {
                detail.append(" | ");
            }
            detail.append(parts[i]);
        }
        return time + "|" + parts[1] + "|" + parts[2] + "|" + detail + "|" + uid;
    }
}
