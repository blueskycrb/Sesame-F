package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 配置加载相关的决策与文案。
 *
 * <p>基线里每次进设置页 / 三级页都在主线程执行 {@code Model.initAllModel()}（销毁并反射重建全部模型与字段）
 * 与 {@code ConfigPreload.prepare()}（约 47 个 IdMap 加载 + 整份 ConfigV2 读取/比较），导入成功后也在 UI 线程再跑一遍。
 * 这里拆出两件事：模型何时可以复用、加载态文案。
 */
public final class ConfigLoadPolicy {

    private ConfigLoadPolicy() {
    }

    /**
     * 是否跳过一次模型重建。
     * <p>配置值由 ConfigV2.load 重新套入已有字段，模型结构本身不变；
     * 只要已经初始化过且注册数量与声明数量一致，就没有必要销毁重建。
     */
    public static boolean shouldSkipModelRebuild(boolean initialized, int loadedModels, int declaredModels) {
        return initialized && loadedModels > 0 && loadedModels == declaredModels;
    }

    public static String loadingText() {
        return "正在加载配置…";
    }

    public static String loadFailedText() {
        return "配置加载失败，请返回重试";
    }
}
