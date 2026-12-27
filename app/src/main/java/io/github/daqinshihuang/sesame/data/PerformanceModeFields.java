package io.github.daqinshihuang.sesame.data;

import io.github.daqinshihuang.sesame.data.modelFieldExt.PerformanceModeBooleanModelField;
import io.github.daqinshihuang.sesame.data.modelFieldExt.PerformanceModeChoiceModelField;
import io.github.daqinshihuang.sesame.data.modelFieldExt.PerformanceModeThreadModelField;

/** 执行强度页的全局字段，顺序即界面顺序。 */
public final class PerformanceModeFields {

    private static final PerformanceModeBooleanModelField ENABLED =
            new PerformanceModeBooleanModelField("performanceModeEnabled", "启用执行强度", false)
                    .setDescription("勾选后按所选档位覆盖全账号、全配置的熔断/冷却/节流设置；不勾选时完全保持现行行为。"
                            + "高档位会显著增加请求频率与账号风控风险");

    private static final PerformanceModeChoiceModelField LEVEL =
            new PerformanceModeChoiceModelField("performanceModeLevel", "执行档位", 0,
                    labels(), descriptions());

    /** 并发线程数：与执行强度正交，可填 2-8，保存后立即生效。 */
    private static final PerformanceModeThreadModelField THREADS =
            new PerformanceModeThreadModelField("threadConcurrency", "并发线程", 2)
                    .setDescription("同时运行的模型数，可填 2-8，默认 2。与上面的执行档位相互独立："
                            + "强度管间隔/重试/预算/熔断，本项只管同时跑几个模型。"
                            + "调高会明显加快整轮，但宿主出故障时会被同时放大——主号建议 2-4。");

    private PerformanceModeFields() {
    }

    private static String[] labels() {
        PerformanceMode.Level[] levels = PerformanceMode.Level.values();
        String[] result = new String[levels.length];
        for (int i = 0; i < levels.length; i++) {
            result[i] = levels[i].getLabel();
        }
        return result;
    }

    private static String[] descriptions() {
        PerformanceMode.Level[] levels = PerformanceMode.Level.values();
        String[] result = new String[levels.length];
        for (int i = 0; i < levels.length; i++) {
            result[i] = levels[i].getDescription();
        }
        return result;
    }

    public static ModelFields getFields() {
        ModelFields fields = new ModelFields();
        fields.addField(ENABLED);
        fields.addField(LEVEL);
        fields.addField(THREADS);
        return fields;
    }
}
