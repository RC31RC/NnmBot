package com.nnm.bot.core.render.spi;

import cn.hutool.core.text.CharSequenceUtil;

import java.util.ServiceLoader.Provider;
import com.nnm.bot.core.render.RenderEngine;
import java.util.Locale;
import cn.hutool.core.util.ObjUtil;

import com.nnm.bot.core.render.engine.OpenHtmlToPdfEngine;
import com.nnm.bot.core.render.engine.PlaywrightEngine;
import com.nnm.bot.core.render.config.RenderPluginProperties;
import lombok.extern.slf4j.Slf4j;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.ServiceLoader;
import java.util.ServiceConfigurationError;
import java.util.stream.Stream;

/** 负责内置与外部渲染提供者的发现、去重和确定性排序。 */
@Slf4j
@Component
public class RenderEngineProviderLoader {

    /** 限制损坏的 ServiceLoader 实现造成无限发现循环。 */
    private static final int MAX_DISCOVERY_ERRORS = 100;

    /** 持有外部插件类加载器，直到 Spring 容器关闭。 */
    private final List<URLClassLoader> classLoaders = new ArrayList<>();

    /**
     * 加载内置提供者并按优先级和标识稳定排序。
     *
     * @param renderPluginProperties 插件发现配置
     * @return 去重后的提供者列表
     */
    public List<RenderEngineProvider> load(RenderPluginProperties renderPluginProperties) {
        renderPluginProperties.validate();
        LinkedHashMap<String, RenderEngineProvider> providers = new LinkedHashMap<>();
        add(providers, new OpenHtmlToPdfProvider());
        add(providers, new PlaywrightProvider());
        if (renderPluginProperties.isEnabled() && renderPluginProperties.isExternalEnabled()) {
            loadExternal(renderPluginProperties.getDirectory(), providers);
        }
        return providers.values().stream()
            .sorted(Comparator.comparingInt(RenderEngineProvider::order).thenComparing(RenderEngineProvider::id))
            .toList();
    }

    /**
     * 从插件目录创建独立类加载器并发现外部 SPI 实现。
     *
     * @param directory 外部 JAR 目录
     * @param providers 已发现的提供者集合
     */
    private void loadExternal(Path directory, LinkedHashMap<String, RenderEngineProvider> providers) {
        if (!Files.isDirectory(directory)) {
            return;
        }
        try (Stream<Path> paths = Files.list(directory)) {
            List<URL> jars =
                paths.filter(path -> path.getFileName().toString().endsWith(".jar")).sorted().map(this::toUrl).toList();
            if (jars.isEmpty()) {
                return;
            }
            URLClassLoader urlClassLoader =
                new URLClassLoader(jars.toArray(URL[]::new), RenderEngineProvider.class.getClassLoader());
            // 延长插件类加载器的生命周期，直到应用关闭时统一释放。
            classLoaders.add(urlClassLoader);
            Iterator<Provider<RenderEngineProvider>> discovered =
                ServiceLoader.load(RenderEngineProvider.class, urlClassLoader).stream().iterator();
            int discoveryErrors = 0;
            while (discoveryErrors < MAX_DISCOVERY_ERRORS) {
                try {
                    if (!discovered.hasNext()) {
                        break;
                    }
                    add(providers, discovered.next().get());
                } catch (RuntimeException | LinkageError | ServiceConfigurationError e) {
                    discoveryErrors++;
                    log.warn("Ignoring broken render provider from {}: {}", directory, e.getMessage());
                }
            }
            if (discoveryErrors == MAX_DISCOVERY_ERRORS) {
                log.warn("Stopped render provider discovery after {} errors from {}", MAX_DISCOVERY_ERRORS, directory);
            }
        } catch (Exception exception) {
            log.warn("Failed to load render providers from {}: {}", directory, exception.getMessage());
        }
    }

    /**
     * 将当前数据转换为URL。
     *
     * @param path 路径
     * @return URL
     */
    private URL toUrl(Path path) {
        try {
            return path.toUri().toURL();
        } catch (IOException ioException) {
            throw new IllegalArgumentException("Invalid render plugin path: " + path, ioException);
        }
    }

    /**
     * 校验提供者并按忽略大小写的 ID 去重。
     *
     * @param providers 已发现的提供者集合
     * @param renderEngineProvider 待注册的提供者
     */
    private void add(LinkedHashMap<String, RenderEngineProvider> providers, RenderEngineProvider renderEngineProvider) {
        if (ObjUtil.isNull(renderEngineProvider)) {
            log.warn("Ignoring null render provider");
            return;
        }
        try {
            String rawId = renderEngineProvider.id();
            if (CharSequenceUtil.isBlank(rawId)) {
                log.warn("Ignoring render provider with blank id");
                return;
            }
            String id = CharSequenceUtil.trim(rawId).toLowerCase(Locale.ROOT);
            // 统一 ID 后再去重，避免不同大小写的重复实现进入选择列表。
            RenderEngineProvider registered =
                new RegisteredProvider(id, renderEngineProvider.order(), renderEngineProvider);
            if (ObjUtil.isNotNull(providers.putIfAbsent(id, registered))) {
                log.warn("Ignoring duplicate render provider id [{}]", id);
            }
        } catch (RuntimeException | LinkageError e) {
            log.warn("Ignoring invalid render provider [{}]: {}", renderEngineProvider.getClass().getName(),
                e.getMessage());
        }
    }

    /** 关闭外部 JAR 类加载器，释放打开的文件句柄。 */
    @PreDestroy
    void closeClassLoaders() {
        for (URLClassLoader classLoader : classLoaders) {
            try {
                classLoader.close();
            } catch (IOException e) {
                log.debug("Failed to close render plugin class loader: {}", e.getMessage());
            }
        }
        classLoaders.clear();
    }

    /** 为默认轻量引擎提供 SPI 适配。 */
    private static final class OpenHtmlToPdfProvider implements RenderEngineProvider {
        /**
         * 返回标识。
         *
         * @return 标识文本
         */
        @Override
        public String id() {
            return "openhtmltopdf";
        }

        /**
         * 返回OpenHTMLToPDF提供器在加载或分发时使用的排序值。
         *
         * @return 订单
         */
        @Override
        public int order() {
            return 20;
        }

        /**
         * 判断可用是否成立。
         *
         * @param context 当前操作使用的渲染引擎提供器上下文
         * @return 可用是否成立
         */
        @Override
        public boolean isAvailable(RenderEngineProviderContext context) {
            return true;
        }

        /**
         * 创建渲染引擎。
         *
         * @param renderEngineProviderContext 渲染引擎提供器上下文
         * @return 渲染引擎
         */
        @Override
        public RenderEngine create(RenderEngineProviderContext renderEngineProviderContext) {
            return new OpenHtmlToPdfEngine(renderEngineProviderContext.templateBaseUri(),
                renderEngineProviderContext.fontPaths());
        }
    }

    /** 为高保真浏览器引擎提供 SPI 适配。 */
    private static final class PlaywrightProvider implements RenderEngineProvider {
        /**
         * 返回标识。
         *
         * @return 标识文本
         */
        @Override
        public String id() {
            return "playwright";
        }

        /**
         * 返回 Playwright 渲染提供者的加载顺序。
         *
         * @return 订单
         */
        @Override
        public int order() {
            return 10;
        }

        /**
         * 判断可用是否成立。
         *
         * @param context 当前操作使用的渲染引擎提供器上下文
         * @return 可用是否成立
         */
        @Override
        public boolean isAvailable(RenderEngineProviderContext context) {
            return new PlaywrightEngine(context.chromiumArgs()).isAvailable();
        }

        /**
         * 创建渲染引擎。
         *
         * @param context 当前操作使用的渲染引擎提供器上下文
         * @return 渲染引擎
         */
        @Override
        public RenderEngine create(RenderEngineProviderContext context) {
            return new PlaywrightEngine(context.chromiumArgs());
        }
    }

    /** 保存规范化标识和排序值，同时委托引擎能力给实际提供者。 */
    private record RegisteredProvider(String id, int order,
        RenderEngineProvider delegate) implements RenderEngineProvider {

        /**
         * 判断可用是否成立。
         *
         * @param context 当前操作使用的渲染引擎提供器上下文
         * @return 可用是否成立
         */
        @Override
        public boolean isAvailable(RenderEngineProviderContext context) {
            return delegate.isAvailable(context);
        }

        /**
         * 创建渲染引擎。
         *
         * @param context 当前操作使用的渲染引擎提供器上下文
         * @return 渲染引擎
         */
        @Override
        public RenderEngine create(RenderEngineProviderContext context) {
            return delegate.create(context);
        }
    }
}
