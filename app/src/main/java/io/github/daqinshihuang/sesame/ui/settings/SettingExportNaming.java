package io.github.daqinshihuang.sesame.ui.settings;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 设置页导出配置的文件名与序号维护。
 *
 * <p>基线每次导出都会重新编译文件名清洗正则、并为每一天的 {@code sequence_MMdd} 只增不减地写一个
 * SharedPreferences key（用久了无限增长）。这里预编译正则、限制用户名长度，并给出一份可清理的旧序号 key
 * 列表（只保留最近若干个历史日期 + 当天）。
 */
public final class SettingExportNaming {

    private static final Pattern INVALID_NAME_CHARS = Pattern.compile("[\\\\/:*?\"<>|\\p{Cntrl}]");
    private static final String DEFAULT_NAME = "默认";
    private static final int MAX_NAME_LENGTH = 40;
    private static final String SEQUENCE_PREFIX = "sequence_";

    private SettingExportNaming() {
    }

    /** 清洗用户名：非法文件名字符与控件字符替换为下划线，空名回退「默认」，并限制长度避免文件名过长。 */
    public static String sanitizeUserName(String raw) {
        String name = raw == null ? "" : raw.trim();
        if (name.isEmpty()) return DEFAULT_NAME;
        name = INVALID_NAME_CHARS.matcher(name).replaceAll("_").trim();
        if (name.isEmpty() || onlyPlaceholders(name)) return DEFAULT_NAME;
        if (name.length() > MAX_NAME_LENGTH) {
            name = name.substring(0, MAX_NAME_LENGTH).trim();
            if (name.isEmpty()) return DEFAULT_NAME;
        }
        return name;
    }

    /** 清洗后只剩占位下划线（如用户名全是非法字符）时不要生成 "____v..." 这种文件名。 */
    private static boolean onlyPlaceholders(String name) {
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c != '_' && !Character.isWhitespace(c)) return false;
        }
        return true;
    }

    /** 当天第一份导出不带序号，第二份起依次 -1、-2… */
    public static String sequenceSuffix(int sequence) {
        return sequence <= 0 ? "" : "-" + sequence;
    }

    /** 导出文件名：{用户名}v{版本}.{MMdd}{-序号}-[{账号}]-config_v2.json */
    public static String fileName(String rawUserName, String version, String date, int sequence, String accountId) {
        String safeAccount = accountId == null || accountId.isEmpty() ? DEFAULT_NAME : accountId;
        return sanitizeUserName(rawUserName) + "v" + (version == null ? "" : version)
                + "." + (date == null ? "" : date) + sequenceSuffix(sequence)
                + "-[" + safeAccount + "]-config_v2.json";
    }

    /**
     * 找出可删除的历史序号 key：保留当天 key 与按 MMdd 降序最近 keepRecent 个其它日期 key。
     * 跨年时 MMdd 字典序不等于时间顺序，但这里只做「留最近几个」的容量回收，不参与文件名序号计算，
     * 删除最旧几天不影响当天的递增序号。
     */
    public static List<String> staleSequenceKeys(Collection<String> keys, String todayKey, int keepRecent) {
        if (keys == null || keys.isEmpty()) return Collections.emptyList();
        List<String> candidates = new ArrayList<>();
        for (String key : keys) {
            if (key != null && key.startsWith(SEQUENCE_PREFIX) && !key.equals(todayKey)) {
                candidates.add(key);
            }
        }
        Collections.sort(candidates, Collections.reverseOrder(String::compareTo));
        int keep = Math.max(0, keepRecent);
        if (candidates.size() <= keep) return Collections.emptyList();
        return new ArrayList<>(candidates.subList(keep, candidates.size()));
    }
}
