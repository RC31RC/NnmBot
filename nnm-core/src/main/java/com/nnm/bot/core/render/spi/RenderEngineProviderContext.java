package com.nnm.bot.core.render.spi;

import cn.hutool.core.util.ObjUtil;

import cn.hutool.core.collection.CollUtil;

import java.util.List;
import java.nio.file.Path;

/**
 * 外部渲染插件需要的最小、稳定上下文，不暴露 Spring 配置对象。
 *
 * @param templateBaseUri HTML 中相对资源的基础地址，不是业务模板来源
 * @param chromiumArgs Chromium 启动参数
 * @param fontPaths 可用字体文件路径
 */
public record RenderEngineProviderContext(String templateBaseUri, List<String> chromiumArgs, List<Path> fontPaths) {

    /**
     * 初始化渲染引擎提供器上下文持有的状态与依赖。
     *
     * @param templateBaseUri 模板基准URI
     * @param chromiumArgs {@code chromium}参数
     */
    public RenderEngineProviderContext(String templateBaseUri, List<String> chromiumArgs) {
        this(templateBaseUri, chromiumArgs, List.of());
    }

    /** 规范化空值并复制集合，避免插件修改调用方持有的配置。 */
    public RenderEngineProviderContext {
        templateBaseUri = ObjUtil.isNull(templateBaseUri) ? "file:///templates/" : templateBaseUri;
        chromiumArgs = CollUtil.isEmpty(chromiumArgs) ? List.of() : List.copyOf(chromiumArgs);
        fontPaths = CollUtil.isEmpty(fontPaths) ? List.of() : List.copyOf(fontPaths);
    }
}
