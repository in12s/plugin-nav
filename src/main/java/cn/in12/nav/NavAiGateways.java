package cn.in12.nav;

import run.halo.app.extension.ReactiveExtensionClient;
import run.halo.app.plugin.extensionpoint.ExtensionGetter;

/**
 * 以反射方式创建 {@link NavAiBridge}，避免 AI Foundation 未安装时提前加载桥接类导致 LinkageError。
 * 先在插件类加载器中探测 {@code run.halo.aifoundation.AiModelService} 是否存在，再实例化桥接实现。
 */
final class NavAiGateways {

    private static final String FOUNDATION_MARKER = "run.halo.aifoundation.AiModelService";
    private static final String BRIDGE_CLASS = "cn.in12.nav.NavAiBridge";

    private NavAiGateways() {}

    /**
     * @return AI Foundation 可用时返回桥接实现；未安装/未启用或类加载失败时返回 null
     */
    static NavAiGateway open(ExtensionGetter extensions) {
        return open(extensions, null, NavAiGateways.class.getClassLoader());
    }

    /** 带扩展客户端（用于读取 AI 模型列表）；AI Foundation 未安装时同样返回 null。 */
    static NavAiGateway open(ExtensionGetter extensions, ReactiveExtensionClient client) {
        return open(extensions, client, NavAiGateways.class.getClassLoader());
    }

    static NavAiGateway open(ExtensionGetter extensions, ClassLoader loader) {
        return open(extensions, null, loader);
    }

    static NavAiGateway open(ExtensionGetter extensions, ReactiveExtensionClient client, ClassLoader loader) {
        try {
            // 仅探测类是否存在，不触发初始化；不存在时会抛 ClassNotFoundException
            Class.forName(FOUNDATION_MARKER, false, loader);
            Class<?> bridge = Class.forName(BRIDGE_CLASS, true, loader);
            Object instance = bridge.getConstructor(ExtensionGetter.class, ReactiveExtensionClient.class)
                .newInstance(extensions, client);
            return instance instanceof NavAiGateway gateway ? gateway : null;
        } catch (ReflectiveOperationException | LinkageError e) {
            return null;
        }
    }
}
