package io.github.daqinshihuang.sesame.data.modelFieldExt;

import com.fasterxml.jackson.annotation.JsonIgnore;

import io.github.daqinshihuang.sesame.data.AccountSwitchConfig;
import io.github.daqinshihuang.sesame.data.GlobalConfigField;
import io.github.daqinshihuang.sesame.data.task.ConcurrencyGate;

/**
 * 并发线程数（同时运行的模型数），2-8，读写公共配置。
 *
 * <p>与执行强度正交：强度管间隔/重试/预算/熔断，本项只管同时跑几个模型。
 * 保存后立即调用 {@link ConcurrencyGate#setLimit(int)}，下一轮派发即按新值放行，无需重启。
 */
public final class PerformanceModeThreadModelField extends IntegerModelField implements GlobalConfigField {

    public PerformanceModeThreadModelField(String code, String name, Integer value) {
        super(code, name, value, ConcurrencyGate.MIN, ConcurrencyGate.MAX);
    }

    @Override
    public Integer getValue() {
        try {
            return ConcurrencyGate.clamp(AccountSwitchConfig.read().getThreadConcurrency());
        } catch (Throwable ignored) {
            return ConcurrencyGate.DEFAULT;
        }
    }

    @Override
    @JsonIgnore
    public String getConfigValue() {
        return String.valueOf(getValue());
    }

    @Override
    @JsonIgnore
    public void setConfigValue(String configValue) {
        applyGlobalValue(configValue);
    }

    @Override
    public boolean applyGlobalValue(Object value) {
        int raw = ConcurrencyGate.DEFAULT;
        if (value instanceof Number) {
            raw = ((Number) value).intValue();
        } else if (value != null) {
            try {
                raw = Integer.parseInt(String.valueOf(value).trim());
            } catch (NumberFormatException ignored) {
                // 非法输入回退默认值，不能按未校验数字改并发
            }
        }
        int normalized = ConcurrencyGate.clamp(raw);
        boolean saved = AccountSwitchConfig.setThreadConcurrency(normalized);
        if (saved) {
            // 立即生效：正在跑的任务不受影响，下一轮派发按新上限放行
            ConcurrencyGate.setLimit(normalized);
        }
        super.setObjectValue(saved ? normalized : getValue());
        return saved;
    }
}
