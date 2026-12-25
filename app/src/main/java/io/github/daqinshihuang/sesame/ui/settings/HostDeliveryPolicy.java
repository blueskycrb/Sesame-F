package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 宿主控制通道的投递反馈文案。
 *
 * <p>基线 HostBridge.send 返回 void：未配对时只发起一次配对请求就把消息丢掉，
 * 调用方却仍提示「已发送 / 已请求刷新 / 保存成功」。这里统一判断投递结果并给出可读提示。
 */
public final class HostDeliveryPolicy {

    private HostDeliveryPolicy() {
    }

    public static boolean isDelivered(boolean sent) {
        return sent;
    }

    public static String unpairedHint() {
        return "尚未连接支付宝，请先在支付宝中启用模块后重试";
    }

    public static String restartNotSentHint() {
        return "配置已保存，但支付宝未响应；请确认支付宝正在运行";
    }
}
