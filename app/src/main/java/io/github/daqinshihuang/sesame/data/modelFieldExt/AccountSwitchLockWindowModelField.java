package io.github.daqinshihuang.sesame.data.modelFieldExt;

import com.fasterxml.jackson.annotation.JsonIgnore;

import io.github.daqinshihuang.sesame.data.AccountSwitchConfig;
import io.github.daqinshihuang.sesame.data.GlobalConfigField;

/**
 * 切号锁定时段（全局配置）。
 * <p>形如 {@code 2200-0600}：只有落在这个时段内才会切号，其余时间保持当前账号不动；
 * 留空表示全天都可切号。值统一读写 config/config_common.json，不跟随登录账号保存。
 */
public class AccountSwitchLockWindowModelField extends StringModelField implements GlobalConfigField {

    public AccountSwitchLockWindowModelField(String code, String name, String value) {
        super(code, name, value);
    }

    @Override
    public String getValue() {
        return AccountSwitchConfig.getAccountSwitchLockWindow();
    }

    @Override
    @JsonIgnore
    public String getConfigValue() {
        return AccountSwitchConfig.getAccountSwitchLockWindow();
    }

    @Override
    @JsonIgnore
    public void setConfigValue(String configValue) {
        applyGlobalValue(configValue);
    }

    /**
     * 只更新内存副本，不落盘：公共配置文件的写入只发生在 {@link #applyGlobalValue(Object)}，
     * 避免字段构造时（模型初始化）就把默认值写进文件、覆盖用户设置。
     */
    @Override
    public void setObjectValue(Object objectValue) {
        value = AccountSwitchConfig.normalizeLockWindow(
                objectValue == null ? "" : String.valueOf(objectValue));
    }

    @Override
    public boolean applyGlobalValue(Object value) {
        boolean saved = AccountSwitchConfig.setAccountSwitchLockWindow(
                value == null ? "" : String.valueOf(value));
        if (saved) {
            this.value = AccountSwitchConfig.getAccountSwitchLockWindow();
        }
        return saved;
    }
}
