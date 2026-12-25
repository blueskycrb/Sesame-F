/*
 * ===== Sesame-F 能力融合 =====
 * 本文件移植自上游：Xu (Sure-Xu)
 * 原包名：见对应上游仓库（已隔离）
 * 现包名：io.github.daqinshihuang.sesame
 * 说明：保留上游版权与原有能力，仅统一包名、导入与兼容接口。
 */
package io.github.daqinshihuang.sesame.hook;

import io.github.daqinshihuang.sesame.util.FileUtil;
import java.io.File;
import org.json.JSONObject;

public final class AccountSwitchSettings {
    private AccountSwitchSettings() {
    }

    public static final class Values {
        public final long activation;
        public final boolean enabled;
        public final int seconds;

        Values(boolean z, int i) {
            this(z, i, 0L);
        }

        Values(boolean z, int i, long j) {
            this.enabled = z;
            this.seconds = i;
            this.activation = j;
        }
    }

    private static File file() {
        return new File(FileUtil.MAIN_DIRECTORY_FILE, "account_switch_settings.json");
    }

    public static synchronized Values read() {
        try {
            File file = file();
            if (file.isFile() && file.length() <= 16384) {
                String all = FileUtil.readFromFile(file);
                JSONObject jSONObject = all.isEmpty() ? new JSONObject() : new JSONObject(all);
                boolean zOptBoolean = jSONObject.optBoolean("enabled", false);
                int iOptInt = jSONObject.optInt("intervalSeconds", AccountSwitchIntervalDraft.DEFAULT_SECONDS);
                long jOptLong = jSONObject.optLong("activation", 0L);
                if (iOptInt < 15 || iOptInt > 86400) {
                    iOptInt = AccountSwitchIntervalDraft.DEFAULT_SECONDS;
                }
                return new Values(zOptBoolean, iOptInt, jOptLong);
            }
            return new Values(false, AccountSwitchIntervalDraft.DEFAULT_SECONDS);
        } catch (Exception unused) {
            return new Values(false, AccountSwitchIntervalDraft.DEFAULT_SECONDS);
        }
    }

    public static boolean saveDraft(boolean z, String str) {
        Values values = read();
        return update(z, AccountSwitchIntervalDraft.resolve(z, str, values.seconds), values);
    }

    private static synchronized boolean update(boolean z, int i, Values values) {
        long j = values.activation;
        if (z && !values.enabled) {
            j++;
        }
        try {
            JSONObject jSONObject = new JSONObject();
            jSONObject.put("enabled", z);
            jSONObject.put("intervalSeconds", Math.max(15, Math.min(AccountSwitchIntervalDraft.MAX_SECONDS, i)));
            jSONObject.put("activation", j);
            if (!FileUtil.write2File(jSONObject.toString(), file())) {
                throw new java.io.IOException("写入账号切换设置失败");
            }
        } catch (Exception unused) {
            return false;
        }
        return true;
    }
}
