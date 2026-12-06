package com.nnm.bot.core.onebot.config;

import java.util.Map;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/** 将 OneBot 渠道配置映射为 Shiro SDK 的原生属性，供自动配置条件和属性绑定使用。 */
@Order(ConfigDataEnvironmentPostProcessor.ORDER + 1)
public final class OneBotShiroEnvironmentPostProcessor implements EnvironmentPostProcessor {
    private static final String CHANNEL_PREFIX = "nnm.bot.channels.onebot.shiro.";
    private static final String SDK_PREFIX = "shiro.";

    /**
     * 在 Spring 建立上下文前补充 OneBot 所需的 Shiro 配置。
     *
     * @param environment 环境
     * @param application {@code application}
     */
    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        // 配置文件已导入，SDK 的条件装配尚未开始。占位符由 Spring 解析，可读取环境变量及启动参数。
        Map<String, Object> properties =
            Map.of(SDK_PREFIX + "task-pool.enable-task-pool", channelProperty("task-pool.enable-task-pool", "true"),
                SDK_PREFIX + "task-pool.core-pool-size", channelProperty("task-pool.core-pool-size", "2"),
                SDK_PREFIX + "task-pool.max-pool-size", channelProperty("task-pool.max-pool-size", "4"),
                SDK_PREFIX + "task-pool.queue-capacity", channelProperty("task-pool.queue-capacity", "100"),
                SDK_PREFIX + "task-pool.keep-alive-time", channelProperty("task-pool.keep-alive-time", "60"),
                SDK_PREFIX + "ws.timeout", channelProperty("ws.timeout", "300"), SDK_PREFIX + "ws.server.enable",
                channelProperty("ws.server.enable", "false"));
        environment.getPropertySources().addFirst(new MapPropertySource("oneBotShiroProperties", properties));
    }

    /**
     * 返回渠道属性。
     *
     * @param name 用于查找或展示的名称
     * @param fallback 降级结果
     * @return 渠道属性文本
     */
    private static String channelProperty(String name, String fallback) {
        return "${" + CHANNEL_PREFIX + name + ":" + fallback + "}";
    }
}
