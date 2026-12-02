package com.nnm.bot.core.jmcomic.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** 注册 JM 上游连接及文件处理配置。 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(JmComicProperties.class)
public class JmComicConfiguration {}
