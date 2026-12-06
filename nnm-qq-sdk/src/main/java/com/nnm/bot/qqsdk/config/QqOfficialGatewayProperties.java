package com.nnm.bot.qqsdk.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** QQ 官方 Gateway 协议和入站执行器配置。 */
@ConfigurationProperties("nnm.bot.channels.qq.gateway")
public record QqOfficialGatewayProperties(@DefaultValue("1048576") int maxPayloadChars, @DefaultValue Inbound inbound) {

    /**
     * 初始化QQ 官方网关持有的状态与依赖。
     *
     * @param maxPayloadChars 最大载荷{@code Chars}
     * @param inbound {@code inbound}
     */
    public QqOfficialGatewayProperties {
        if (maxPayloadChars < 1) {
            throw new IllegalArgumentException("QQ Gateway 载荷字符上限必须为正数");
        }
    }

    /** Gateway 入站任务的虚拟线程并发和等待队列预算。 */
    public record Inbound(@DefaultValue("1") int concurrency, @DefaultValue("16") int queueCapacity) {

        /**
         * 初始化{@code Inbound}持有的状态与依赖。
         *
         * @param concurrency 并发度
         * @param queueCapacity 队列容量
         */
        public Inbound {
            if (concurrency < 1 || queueCapacity < 1) {
                throw new IllegalArgumentException("QQ Gateway 入站执行器容量必须为正数");
            }
        }
    }
}
