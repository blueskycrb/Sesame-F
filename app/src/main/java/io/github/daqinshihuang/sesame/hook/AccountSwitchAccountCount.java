/*
 * ===== Sesame-F 能力融合 =====
 * 本文件移植自上游：Xu (Sure-Xu)
 * 原包名：见对应上游仓库（已隔离）
 * 现包名：io.github.daqinshihuang.sesame
 * 说明：保留上游版权与原有能力，仅统一包名、导入与兼容接口。
 */
package io.github.daqinshihuang.sesame.hook;

import io.github.daqinshihuang.sesame.ui.settings.WriteResultPolicy;
import io.github.daqinshihuang.sesame.util.FileUtil;
import java.io.File;
import org.json.JSONObject;

public final class AccountSwitchAccountCount {
    private static final long FRESH_MS = 90000;

    private AccountSwitchAccountCount() {
    }

    private static File file() {
        return new File(FileUtil.MAIN_DIRECTORY_FILE, "account_switch_count.json");
    }

    static void publish(int i) {
        if (i < -1 || i > 32) {
            return;
        }
        try {
            JSONObject jSONObject = new JSONObject();
            jSONObject.put("count", i);
            jSONObject.put("updatedAt", System.currentTimeMillis());
            if (!WriteResultPolicy.isSaved(FileUtil.write2File(jSONObject.toString(), file()))) {
                io.github.daqinshihuang.sesame.util.Log.err(
                        "AccountSwitchAccountCount",
                        WriteResultPolicy.failedText("本机可轮询账号数"));
            }
        } catch (Throwable unused) {
        }
    }

    public static String label() {
        try {
            File file = file();
            if (file.isFile() && file.length() <= 256) {
                try {
                    JSONObject jSONObject = new JSONObject(FileUtil.readFromFile(file));
                    int iOptInt = jSONObject.optInt("count", -1);
                    long jOptLong = jSONObject.optLong("updatedAt", 0L);
                    long jCurrentTimeMillis = System.currentTimeMillis();
                    if (iOptInt >= 0 && iOptInt <= 32) {
                        if (jCurrentTimeMillis - jOptLong > FRESH_MS) {
                            return "上次读取可轮询账号：" + iOptInt + "个（等待支付宝更新）";
                        }
                        StringBuilder sb = new StringBuilder();
                        sb.append("本机可轮询账号：");
                        sb.append(iOptInt);
                        sb.append("个");
                        sb.append(iOptInt < 2 ? "（至少2个才能轮询）" : "");
                        return sb.toString();
                    }
                    return "本机可轮询账号：等待读取（请先打开支付宝）";
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable unused) {
        }
        return "本机可轮询账号：等待读取（请先打开支付宝）";
    }
}
