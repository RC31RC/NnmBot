package com.nnm.bot.core.plugin.response;

import cn.hutool.core.text.CharSequenceUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.core.group.service.BotGroupCommandContext;
import com.nnm.bot.core.group.service.BotGroupCommandContextResolver;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.messaging.render.BotImageRenderer;
import com.nnm.bot.core.messaging.render.RenderedCommandImage;
import com.nnm.bot.core.metrics.BotMetrics;
import com.nnm.bot.core.plugin.api.CommandAttachment;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.CommandTemplateDTO;
import com.nnm.bot.core.plugin.api.CommandTemplateProvider;
import com.nnm.bot.core.plugin.api.ReplyBlock.Image;
import com.nnm.bot.core.plugin.api.ReplyBlock.Text;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.CommandTemplateConstants;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene.Common;
import com.nnm.bot.core.plugin.registry.RuntimeCommand;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.Resource;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** 只负责模板选取、渲染和文字降级，资源仍由本次发送作用域统一释放。 */
@Slf4j
@Component
class CommandReplyRenderer {
    /** 记录模板查询和图片就绪耗时。 */
    @Autowired(required = false)
    private MeterRegistry meterRegistry;
    /** 延迟获取可选图片渲染器，避免渲染实现成为核心启动硬依赖。 */
    @Resource
    private ObjectProvider<BotImageRenderer> botImageRendererProvider;
    /** 允许平台适配器提供可复用的图片缓存。 */
    @Resource
    private List<CommandImageCache> commandImageCaches = List.of();
    /** 解码结构化命令结果中的 JSON 数据。 */
    @Resource
    private ObjectMapper objectMapper;
    /** 查询触发命令的逻辑群组及其主题中启用的场景模板。 */
    @Resource
    private BotGroupCommandContextResolver botGroupCommandContextResolver;
    /** 按逻辑群主题延迟查找启用的命令场景模板。 */
    @Resource
    private ObjectProvider<CommandTemplateProvider> commandTemplateProviderLookup;
    /** 将结构化结果投影为文本回复。 */
    @Resource
    private CommandDataTextFormatter commandDataTextFormatter;

    /**
     * 将逻辑模板数据渲染成可投递的内容块。
     *
     * @param invocation 本次命令调用
     * @param command 命令
     * @param result 当前操作使用的命令结果
     * @param resources 本次发送作用域负责清理的资源
     * @param replyResourceValidator 当前投递独享的资源校验器
     * @return 包含业务状态和待回复内容的命令结果
     */
    CommandResult renderHtmlData(CommandInvocation invocation, RuntimeCommand command, CommandResult result,
        Set<CommandAttachment> resources, ReplyResourceValidator replyResourceValidator) {
        ReplyBlock.HtmlData<?> dataBlock = htmlData(result);
        if (dataBlock == null)
            return result;
        BotMessageContext origin = invocation.context();
        String trace = origin.traceId();
        String code = command.descriptor().code();
        CommandTemplateProvider commandTemplateProvider = commandTemplateProviderLookup.getIfAvailable();
        if (commandTemplateProvider == null)
            return textFallback(result, dataBlock);
        Optional<BotGroupCommandContext> group = botGroupCommandContextResolver.resolve(origin);
        long lookupStarted = System.nanoTime();
        Optional<CommandTemplateDTO> commandTemplate = group.isPresent()
            ? commandTemplateProvider.findForGroup(group.get().group().getId(), code, dataBlock.scene())
            : commandTemplateProvider.find(CommandTemplateConstants.DEFAULT_THEME_ID, code, dataBlock.scene());
        BotMetrics.duration(meterRegistry, "template", System.nanoTime() - lookupStarted);
        CommandTemplateDTO template = commandTemplate.orElse(null);
        if (template == null) {
            log.info("回复场景缺少模板，使用文字 trace={} 命令={} 场景={}", trace, code, dataBlock.scene().code());
            return textFallback(result, dataBlock);
        }

        BotImageRenderer renderer = botImageRendererProvider.getIfAvailable();
        if (renderer == null)
            return textFallback(result, dataBlock);
        log.info("开始渲染回复图片 trace={} 命令={} 场景={} 模板={}", trace, code, dataBlock.scene().code(), template.code());
        long started = System.nanoTime();
        try {
            Map<String, Object> data = renderData(invocation, command, template, dataBlock);
            // 查询型插件自行决定返回范围。渲染层完整保留正文、图标和插件提供的操作。
            RenderedCommandImage rendered = renderCard(code, dataBlock.scene(), template, data, renderer);
            Image image = image(rendered.content());
            resources.add(image.resource());
            replyResourceValidator.validate(image.resource(), true);
            log.info("回复图片就绪 trace={} 命令={} 模板={} 字节数={} 素材齐全={} 耗时ms={}", trace, code, template.code(),
                rendered.content().length, rendered.assetsComplete(),
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
            BotMetrics.duration(meterRegistry, "image", System.nanoTime() - started);
            return replaceHtmlData(result, List.of(image));
        } catch (RuntimeException failure) {
            BotMetrics.event(meterRegistry, "image.fallback");
            log.warn("回复图片渲染失败，使用文字 trace={} 命令={} 模板={}", trace, code, template.code(), failure);
            return textFallback(result, dataBlock);
        }
    }

    /** 以插件提供的完整展示数据查找缓存或渲染一次。 */
    private RenderedCommandImage renderCard(String commandCode, CommandTemplateScene scene,
        CommandTemplateDTO template, Map<String, Object> data, BotImageRenderer renderer) {
        for (CommandImageCache commandImageCache : commandImageCaches) {
            Optional<RenderedCommandImage> cached =
                commandImageCache.renderIfSupported(commandCode, scene, template, data, renderer);
            if (cached.isPresent())
                return cached.get();
        }
        return renderer.renderHtml(template.html(), renderer.snapshot(data));
    }

    /**
     * 返回HTML 模板数据。
     *
     * @param result 当前操作使用的命令结果
     * @return HTML 模板数据
     */
    ReplyBlock.HtmlData<?> htmlData(CommandResult result) {
        return result.blocks().stream().filter(ReplyBlock.HtmlData.class::isInstance)
            .map(block -> (ReplyBlock.HtmlData<?>)block).findFirst().orElse(null);
    }

    /**
     * 返回文字降级文案。
     *
     * @param result 当前操作使用的命令结果
     * @param block 内容块
     * @return 包含业务状态和待回复内容的命令结果
     */
    CommandResult textFallback(CommandResult result, ReplyBlock.HtmlData<?> block) {
        String formatted = block.plainText();
        if (CharSequenceUtil.isBlank(formatted))
            formatted = commandDataTextFormatter.format(block.data(), null);
        ReplyBlock.Text text = new ReplyBlock.Text(CharSequenceUtil.isBlank(formatted) ? "没有可展示的数据" : formatted);
        return replaceHtmlData(result, List.of(text));
    }

    /**
     * 在原有回复块顺序中替换已渲染的 HTML 数据块。
     *
     * @param result 当前操作使用的命令结果
     * @param replacement {@code replacement}
     * @return 包含业务状态和待回复内容的命令结果
     */
    private CommandResult replaceHtmlData(CommandResult result, List<ReplyBlock> replacement) {
        return result.withBlocks(result.blocks().stream()
            .flatMap(block -> block instanceof ReplyBlock.HtmlData<?> ? replacement.stream() : Stream.of(block))
            .toList());
    }

    /**
     * 将渲染结果转换为本次发送独占的内存附件。
     *
     * @param bytes 字节
     * @return 图像
     */
    private ReplyBlock.Image image(byte[] bytes) {
        return new ReplyBlock.Image(new CommandAttachment("reply.png", "image/png", bytes));
    }

    /** 将插件已有的用法说明加入支持该变量的结果模板。 */
    private Map<String, Object> renderData(CommandInvocation invocation, RuntimeCommand command,
        CommandTemplateDTO template, ReplyBlock.HtmlData<?> block) {
        Map<String, Object> data = TemplateVariables.from(objectMapper, block.templateData());
        if (template.html().contains(CommandTemplateConstants.COMMAND_TRIGGER_VARIABLE)) {
            data = new LinkedHashMap<>(data);
            data.put(CommandTemplateConstants.COMMAND_TRIGGER_VARIABLE, invocation.matchedAlias());
        }
        if (Common.USAGE.code().equals(block.scene().code())
            || !template.html().contains(CommandTemplateConstants.COMMAND_USAGE_VARIABLE))
            return data;
        String usage = command.plugin().resultUsage(invocation);
        if (CharSequenceUtil.isBlank(usage))
            return data;
        Map<String, Object> enriched = new LinkedHashMap<>(data);
        if (command.configuration().leadingArgumentsEnabled()) {
            String example = command.plugin().leadingArgumentsExample(invocation);
            if (CharSequenceUtil.isNotBlank(example))
                usage += " · " + example;
        }
        enriched.put(CommandTemplateConstants.COMMAND_USAGE_VARIABLE, usage);
        return enriched;
    }

}
