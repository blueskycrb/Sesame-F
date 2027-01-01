package io.github.daqinshihuang.sesame.data;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import io.github.daqinshihuang.sesame.data.modelFieldExt.BooleanModelField;
import io.github.daqinshihuang.sesame.data.task.ModelTask;
import io.github.daqinshihuang.sesame.model.base.ModelOrder;
import io.github.daqinshihuang.sesame.ui.settings.ConfigLoadPolicy;
import io.github.daqinshihuang.sesame.util.Log;
import lombok.Getter;

public abstract class Model {

    private static final Map<String, ModelConfig> modelConfigMap = new LinkedHashMap<>();

    private static final Map<String, ModelConfig> readOnlyModelConfigMap = Collections.unmodifiableMap(modelConfigMap);

    private static final Map<ModelGroup, Map<String, ModelConfig>> groupModelConfigMap = new LinkedHashMap<>();

    private static final Map<Class<? extends Model>, Model> modelMap = new ConcurrentHashMap<>();

    private static final List<Class<? extends Model>> modelClazzList = ModelOrder.getClazzList();

    @Getter
    private static final Model[] modelArray = new Model[modelClazzList.size()];

    private static final List<Model> modelList = Arrays.asList(modelArray);

    private static final List<Model> readOnlyModelList = Collections.unmodifiableList(modelList);

    private final BooleanModelField enableField;

    public final BooleanModelField getEnableField() {
        return enableField;
    }

    public Model() {
        this.enableField = new BooleanModelField("enable", getEnableFieldName(), isDefaultEnable());
    }

    /**
     * 模块总开关的代码默认值（配置里没有该键时生效）。
     * <p>默认全部关闭；精简版默认要自动运行的活动（如金豆夺宝）可覆写返回 true，
     * 老配置里缺少该模块的键时也能直接启用，不必手工去配置页勾选。
     */
    protected boolean isDefaultEnable() {
        return false;
    }

    public String getEnableFieldName() {
        return "开启" + getName();
    }

    public final Boolean isEnable() {
        return enableField.getValue();
    }

    public ModelType getType() {
        return ModelType.NORMAL;
    }

    public abstract String getName();

    public abstract ModelGroup getGroup();

    public abstract ModelFields getFields();

    public void prepare() {}

    public void boot(ClassLoader classLoader) {}

    public void destroy() {}

    public static Map<String, ModelConfig> getModelConfigMap() {
        return readOnlyModelConfigMap;
    }

    public static Set<ModelGroup> getGroupModelConfigGroupSet() {
        return groupModelConfigMap.keySet();
    }

    public static List<Map<String, ModelConfig>> getGroupModelConfigMapList() {
        List<Map<String, ModelConfig>> list = new ArrayList<>();
        for (Map<String, ModelConfig> modelConfigMap : groupModelConfigMap.values()) {
            list.add(Collections.unmodifiableMap(modelConfigMap));
        }
        return list;
    }

    public static Map<String, ModelConfig> getGroupModelConfig(ModelGroup modelGroup) {
        Map<String, ModelConfig> map = groupModelConfigMap.get(modelGroup);
        if (map == null) {
            return Collections.emptyMap();
        }
        return Collections.unmodifiableMap(map);
    }

    public static Boolean hasModel(Class<? extends Model> modelClazz) {
        return modelMap.containsKey(modelClazz);
    }

    @SuppressWarnings("unchecked")
    public static <T extends Model> T getModel(Class<T> modelClazz) {
        return (T) modelMap.get(modelClazz);
    }

    public static List<Model> getModelList() {
        return readOnlyModelList;
    }

    /** 是否已完成一次完整的模型构建（供 ensureInitAllModel 判断能否复用） */
    private static volatile boolean initialized = false;

    /**
     * 仅在尚未构建或构建不完整时才重建模型。
     * <p>设置页每次进入都会调 initAllModel：它会销毁并反射重建全部模型与字段；
     * 同一进程里反复打开设置页/分组页是纯浪费，配置值由 ConfigV2.load 重新套入，模型结构不变。
     */
    public static synchronized void ensureInitAllModel() {
        if (ConfigLoadPolicy.shouldSkipModelRebuild(initialized, modelMap.size(), modelClazzList.size())) {
            return;
        }
        initAllModel();
    }

    public static synchronized void initAllModel() {
        destroyAllModel();
        for (int i = 0, len = modelClazzList.size(); i < len; i++) {
            Class<? extends Model> modelClazz = modelClazzList.get(i);
            try {
                Model model = modelClazz.getDeclaredConstructor().newInstance();
                ModelConfig modelConfig = new ModelConfig(model);
                modelArray[i] = model;
                modelMap.put(modelClazz, model);
                String modelCode = modelConfig.getCode();
                modelConfigMap.put(modelCode, modelConfig);
                ModelGroup group = modelConfig.getGroup();
                Map<String, ModelConfig> modelConfigMap = groupModelConfigMap.get(group);
                if (modelConfigMap == null) {
                    modelConfigMap = new LinkedHashMap<>();
                    groupModelConfigMap.put(group, modelConfigMap);
                }
                modelConfigMap.put(modelCode, modelConfig);
            } catch (Exception | LinkageError e) {
                // 单个模型构造失败不能中断其余模型的注册：原先只捕 ReflectiveOperationException，
                // 构造器抛运行时异常会冒泡出 initAllModel，其后的模型全部不注册、任务链整段缺失。
                // 同步写运行日志：否则只进 error 文件时，配置里的模型被当成废弃键清理却很难定位。
                Log.record("模型初始化失败[" + modelClazz.getSimpleName() + "]: " + e);
                Log.printStackTrace(e);
            }
        }
        initialized = true;
    }

    /**
     * 把所有字段的值恢复到代码默认值。
     * <p>模型现在会被复用（见 {@link #ensureInitAllModel()}），加载配置前必须先归零：
     * 磁盘上缺省的键不能继承上一次加载（可能是别的账号）留下的值。
     */
    public static synchronized void resetAllFieldValues() {
        for (ModelConfig modelConfig : modelConfigMap.values()) {
            try {
                for (ModelField<?> field : modelConfig.getFields().values()) {
                    field.reset();
                }
            } catch (Exception e) {
                Log.printStackTrace(e);
            }
        }
    }

    public static synchronized void bootAllModel(ClassLoader classLoader) {
        for (Model model : modelArray) {
            try {
                model.prepare();
            } catch (Exception e) {
                Log.printStackTrace(e);
            }
            try {
                if (model.getEnableField().getValue()) {
                    model.boot(classLoader);
                }
            } catch (Exception e) {
                Log.printStackTrace(e);
            }
        }
    }

    public static synchronized void destroyAllModel() {
        for (int i = 0, len = modelArray.length; i < len; i++) {
            Model model = modelArray[i];
            if (model != null) {
                try {
                    if (ModelType.TASK == model.getType()) {
                        ((ModelTask) model).stopTask();
                    }
                    model.destroy();
                } catch (Exception e) {
                    Log.printStackTrace(e);
                }
                modelArray[i] = null;
            }
            modelMap.clear();
            modelConfigMap.clear();
        }
    }

}
