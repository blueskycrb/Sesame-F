package io.github.daqinshihuang.sesame.data.modelFieldExt;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import io.github.daqinshihuang.sesame.data.ModelField;

/**
 * 「结束风控」专用字段：本身不保存任何配置值，只把当前档位与降档动作暴露给设置页。
 * <p>展开后列出当前档位允许降到的等级（L3 可填 0/1/2，L2 可填 0/1），点选即生效。
 * 与 {@link EmptyModelField} 一样不参与配置读写，避免把一次性的操作当成配置持久化。
 */
public class RiskThrottleModelField extends ModelField<Object> {

    private final IntSupplier currentLevelSupplier;
    private final IntFunction<Integer> levelApplier;
    private final Supplier<String> uidSupplier;

    public RiskThrottleModelField(String code, String name,
                                  IntSupplier currentLevelSupplier,
                                  IntFunction<Integer> levelApplier,
                                  Supplier<String> uidSupplier) {
        super(code, name, null);
        this.currentLevelSupplier = currentLevelSupplier;
        this.levelApplier = levelApplier;
        this.uidSupplier = uidSupplier;
    }

    @Override
    public String getType() {
        return "RISK_THROTTLE";
    }

    @Override
    public void setObjectValue(Object value) {
    }

    /** 当前档位，实时读取，界面据此列出可降到的等级 */
    @JsonIgnore
    public int getCurrentLevel() {
        return currentLevelSupplier == null ? 0 : currentLevelSupplier.getAsInt();
    }

    /** 降到指定等级，返回生效后的档位 */
    @JsonIgnore
    public int applyLevel(int target) {
        return levelApplier == null ? getCurrentLevel() : levelApplier.apply(target);
    }

    /**
     * 当前账号 uid，供界面回调宿主时带上。
     * <p>单独暴露是因为 Lombok 生成的 {@code UserIdMap.getCurrentUid()} 对 Kotlin 不可见。
     */
    @JsonIgnore
    public String getUid() {
        return uidSupplier == null ? null : uidSupplier.get();
    }
}
