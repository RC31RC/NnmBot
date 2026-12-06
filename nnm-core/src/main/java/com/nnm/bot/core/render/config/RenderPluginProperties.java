package com.nnm.bot.core.render.config;

import cn.hutool.core.util.ObjUtil;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;

/** 内置与外部渲染引擎提供者的发现配置。 */
@ConfigurationProperties(prefix = "nnm.system.render.plugins")
public class RenderPluginProperties {

    /** 是否启用渲染提供者发现。 */
    private boolean enabled = true;
    /** 外部 JAR 会在当前进程内执行代码，因此必须显式开启发现。 */
    private boolean externalEnabled;
    /** 外部提供者 JAR 所在目录。 */
    private Path directory = Path.of("./plugin");
    /** 指定提供者标识；为空时使用渲染策略自动选择。 */
    private String provider;

    /**
     * 判断启用是否成立。
     *
     * @return 启用是否成立
     */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * 更新启用。
     *
     * @param enabled 启用
     */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /**
     * 判断外部启用是否成立。
     *
     * @return 外部启用是否成立
     */
    public boolean isExternalEnabled() {
        return externalEnabled;
    }

    /**
     * 更新外部启用。
     *
     * @param externalEnabled 外部启用
     */
    public void setExternalEnabled(boolean externalEnabled) {
        this.externalEnabled = externalEnabled;
    }

    /**
     * 读取目录。
     *
     * @return 路径
     */
    public Path getDirectory() {
        return directory;
    }

    /**
     * 更新目录。
     *
     * @param directory 目录
     */
    public void setDirectory(Path directory) {
        this.directory = directory;
    }

    /**
     * 读取提供器。
     *
     * @return 提供器文本
     */
    public String getProvider() {
        return provider;
    }

    /**
     * 更新提供器。
     *
     * @param provider 提供器
     */
    public void setProvider(String provider) {
        this.provider = provider;
    }

    /**
     * 校验插件目录配置。
     *
     * @throws IllegalArgumentException 插件目录为空时
     */
    public void validate() {
        if (ObjUtil.isNull(directory)) {
            throw new IllegalArgumentException("nnm.system.render.plugins.directory must not be null");
        }
    }
}
