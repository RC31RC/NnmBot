package com.nnm.bot.core.plugin.response;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import com.nnm.bot.core.channel.constant.BotChannelErrorCode;
import com.nnm.bot.core.plugin.response.CommandReplyRouter.Selection;
import com.nnm.bot.core.resource.ResourceScope;
import com.nnm.bot.core.plugin.response.DeliveryReport.Item;
import com.nnm.bot.core.plugin.api.ReplyBlock.File;
import com.nnm.bot.core.plugin.api.ReplyBlock.Image;
import com.nnm.bot.core.plugin.api.ReplyBlock.Text;
import java.io.InputStream;
import java.util.Iterator;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.core.config.ReplyProperties;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.messaging.model.PreparedBotMessage;
import com.nnm.bot.core.messaging.model.BotMessageSendPermit;
import com.nnm.bot.core.messaging.render.BotImageRenderer;
import com.nnm.bot.core.messaging.render.RenderedCommandImage;
import com.nnm.bot.core.plugin.api.CommandAttachment;
import com.nnm.bot.core.plugin.api.CommandExecutionConfigurationDTO;
import com.nnm.bot.core.plugin.api.CommandTemplateDTO;
import com.nnm.bot.core.plugin.api.CommandTemplateProvider;
import com.nnm.bot.core.plugin.constant.CommandTemplateConstants;
import com.nnm.bot.core.group.service.BotGroupCommandContextResolver;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyMessage;
import com.nnm.bot.core.plugin.constant.CommandDeliveryConstants.DeliveryStatus;
import com.nnm.bot.core.plugin.constant.CommandDeliveryConstants.ReplyStage;
import com.nnm.bot.core.plugin.CommandLog;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.registry.RuntimeCommand;
import com.nnm.bot.core.plugin.response.receipt.DeliveryReceiptContextDTO;
import com.nnm.bot.core.plugin.response.receipt.DeliveryReceiptService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/** 规划、准备并投递命令回复，同时收敛资源清理与发送结果。 */
@Slf4j
@Component
public class CommandResponseDispatcher {
    /** 执行具体平台的消息创建请求。 */
    @Resource
    private ReplyDeliveryExecutor deliveryExecutor;
    /** 生成回复报告并处理未知回执。 */
    @Resource
    private DeliveryReceiptService deliveryReceipts;
    /** 延迟获取可选图片渲染器，避免渲染实现成为核心启动硬依赖。 */
    @Resource
    private ObjectProvider<BotImageRenderer> imageRendererProvider;
    /** 允许平台适配器提供可复用的图片缓存。 */
    @Resource
    private List<CommandImageCache> imageCaches = List.of();
    /** 解码结构化命令结果中的 JSON 数据。 */
    @Resource
    private ObjectMapper jsonObjectMapper;
    /** 查询触发命令的逻辑群组及其主题中启用的场景模板。 */
    @Resource
    private BotGroupCommandContextResolver groupResolver;
    /** 按逻辑群主题延迟查找启用的命令场景模板。 */
    @Resource
    private ObjectProvider<CommandTemplateProvider> templateProvider;
    /** 将结构化结果投影为文本回复。 */
    @Resource
    private CommandDataTextFormatter dataTextFormatter;
    /** 选择回复原消息或授权的主动发送目标。 */
    @Resource
    private CommandReplyRouter replyRouter;
    /** 按渠道能力和展示策略规划消息分组。 */
    @Resource
    private ReplyPlanner planner;
    /** 将关联命令追加到可交互回复中。 */
    @Resource
    private RelatedActionAppender relatedActionAppender;
    /** 提供回复大小、像素与资源边界。 */
    @Resource
    private ReplyProperties limits;

    /**
     * 为普通命令结果创建独立资源作用域并完成回复派发。
     *
     * @param origin 触发命令的原消息
     * @param command 当前运行时命令
     * @param result 命令结果
     * @return 每项回复的投递状态
     */
    public DeliveryReport dispatch(BotMessageContext origin, RuntimeCommand command, CommandResult result) {
        return dispatch(origin, command, result, new ResourceScope());
    }

    /** 使用调用入口的资源作用域，覆盖结算替换附件与最终回复产生的资源。 */
    public DeliveryReport dispatch(BotMessageContext origin, RuntimeCommand command, CommandResult result,
        ResourceScope resources) {
        return dispatch(origin, command, command.configuration(), result, resources);
    }

    /**
     * 通过相同渠道能力与资源约束发送系统通知文本。
     *
     * @param context 目标消息上下文
     * @param message 通知内容
     */
    public void dispatchNotice(BotMessageContext context, String message) {
        if (message != null && !CharSequenceUtil.isBlank(message)) {
            dispatch(context, null, CommandExecutionConfigurationDTO.defaults(), CommandResult.text(message),
                new ResourceScope());
        }
    }

    /**
     * 派发投递结果。
     *
     * @param origin 源站
     * @param runtimeCommand 运行时命令
     * @param configuration 配置
     * @param commandResult 命令结果
     * @param scope 作用域
     * @return 投递结果
     */
    private DeliveryReport dispatch(BotMessageContext origin, RuntimeCommand runtimeCommand,
        CommandExecutionConfigurationDTO configuration, CommandResult commandResult, ResourceScope scope) {
        String trace = origin.traceId();
        String commandCode = runtimeCommand == null ? "系统提示" : runtimeCommand.descriptor().code();
        ReplyStage stage = ReplyStage.COMPOSE;
        long started = System.nanoTime();
        long routeStarted = 0;
        long prepareStarted = 0;
        long sendStarted = 0;
        long cleanupStarted = 0;
        List<Item> items = new ArrayList<>();
        List<String> cleanupFailures = new ArrayList<>();
        Set<CommandAttachment> resources = new LinkedHashSet<>(commandResult.resources());
        List<PreparedBotMessage> transmissions = new ArrayList<>();
        List<BotMessageSendPermit> permits = List.of();
        List<ResponsePlan> prepared = List.of();
        Selection selection = null;
        BotMessageContext botMessageContext = origin;
        RuntimeException failure = null;
        Throwable primary = null;
        int attempted = -1;
        try {
            if (!configuration.enabled())
                throw new BusinessException(CommandErrorCode.COMMAND_DISABLED);
            if (runtimeCommand != null)
                commandResult = relatedActionAppender.resolve(origin, runtimeCommand, commandResult);
            stage = ReplyStage.RENDER;
            CommandResult content = commandResult;
            if (runtimeCommand != null)
                commandResult = renderHtmlData(origin, runtimeCommand, content, resources);
            resources.addAll(commandResult.resources());
            stage = ReplyStage.ROUTE;
            routeStarted = System.nanoTime();
            try {
                selection = replyRouter.select(origin, runtimeCommand == null ? null : runtimeCommand.descriptor(),
                    configuration, commandResult);
            } catch (BusinessException unavailable) {
                // 只有尚未准备发送、且本次确实生成了场景图片时，才重新按文字规划渠道。
                if (unavailable.getCode() != BotChannelErrorCode.REPLY_INSTANCE_UNAVAILABLE.getCode()
                    || htmlData(content) == null || commandResult.resources().equals(content.resources()))
                    throw unavailable;
                ReplyBlock.HtmlData<?> data = htmlData(content);
                selection =
                    replyRouter.select(origin, runtimeCommand.descriptor(), configuration, textFallback(content, data));
            }
            botMessageContext = selection.context();
            permits = selection.permits();
            prepared = planner.compile(botMessageContext, prepare(selection.plans(), resources, runtimeCommand != null));
            if (permits.size() < prepared.size())
                throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "回复发送许可不足以覆盖已准备的消息");
            log.info("回复已选定渠道 trace={} 命令={} 渠道={} 机器人={} 会话={} 消息数={}", trace, commandCode,
                botMessageContext.platform(), botMessageContext.botAccountId(), botMessageContext.scope(),
                prepared.size());
            stage = ReplyStage.PREPARE;
            prepareStarted = System.nanoTime();
            for (int index = 0; index < prepared.size(); index++) {
                ResponsePlan plan = prepared.get(index);
                replyRouter.validate(selection, runtimeCommand == null ? null : runtimeCommand.descriptor());
                log.info("准备渠道素材 trace={} 命令={} 渠道={} 第{}条 内容类型={}", trace, commandCode, botMessageContext.platform(),
                    index + 1, plan.blocks().stream().map(block -> block.getClass().getSimpleName()).toList());
                transmissions.add(deliveryExecutor.prepare(botMessageContext, plan, permits.get(index)));
            }
            stage = ReplyStage.SEND;
            sendStarted = System.nanoTime();
            for (int index = 0; index < prepared.size(); index++) {
                // 准备耗时可能跨越 owner/配置变更；检查失败属于未提交，不是结果未知。
                replyRouter.validate(selection, runtimeCommand == null ? null : runtimeCommand.descriptor());
                attempted = index;
                log.info("向渠道发送回复 trace={} 命令={} 渠道={} 第{}条", trace, commandCode, botMessageContext.platform(),
                    index + 1);
                items.add(deliveryExecutor.send(transmissions.get(index), prepared.get(index),
                    botMessageContext.botAccountId()));
                attempted = -1;
            }
        } catch (RuntimeException exception) {
            primary = failure = exception;
            if (prepared.isEmpty()) {
                items.add(new DeliveryReport.Item(0, 0, botMessageContext.botAccountId(), null, DeliveryStatus.NOT_SENT,
                    exception.getMessage()));
            } else {
                for (int i = items.size(); i < prepared.size(); i++) {
                    DeliveryStatus status = deliveryReceipts.failureStatus(i == attempted, exception);
                    items.add(item(botMessageContext, prepared.get(i), status, exception.getMessage()));
                }
            }
        } catch (Error error) {
            primary = error;
            throw error;
        } finally {
            cleanupStarted = System.nanoTime();
            scope.addAll(resources);
            scope.addAll(permits);
            scope.addAll(transmissions);
            cleanupResources(trace, scope, primary, cleanupFailures);
        }
        DeliveryReceiptContextDTO receiptContext = new DeliveryReceiptContextDTO(botMessageContext.platform(),
            botMessageContext.conversationId(), trace, runtimeCommand == null ? null : commandCode);
        DeliveryReport report = deliveryReceipts.finish(receiptContext, items, prepared, cleanupFailures, failure);
        long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
        if (failure != null) {
            log.warn("回复投递失败 trace={} 命令={} 渠道={} 阶段={} 结果={} 原因={} 耗时ms={} 清理失败数={}", trace, commandCode,
                botMessageContext.platform(), stage.getLabel(), report.outcome().getLabel(), CommandLog.reason(failure),
                elapsed, cleanupFailures.size());
            throw new ReplyDeliveryException(report, failure);
        }
        log.info("回复处理结束 trace={} 命令={} 渠道={} 结果={} 消息数={} 耗时ms={} 选路ms={} 素材准备ms={} 渠道发送ms={} 清理ms={} 清理失败数={}", trace,
            commandCode, botMessageContext.platform(), report.outcome().getLabel(), items.size(), elapsed,
            TimeUnit.NANOSECONDS.toMillis(prepareStarted - routeStarted),
            TimeUnit.NANOSECONDS.toMillis(sendStarted - prepareStarted),
            TimeUnit.NANOSECONDS.toMillis(cleanupStarted - sendStarted),
            TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - cleanupStarted), cleanupFailures.size());
        return report;
    }

    /** 清理错误只追加诊断；主 Error 始终原样传播，其他致命错误也不降格为投递报告。 */
    private void cleanupResources(String trace, ResourceScope scope, Throwable primary, List<String> failures) {
        try {
            for (Exception cleanup : scope.closeFailures()) {
                if (primary != null && primary != cleanup)
                    primary.addSuppressed(cleanup);
                failures.add(cleanup.toString());
                log.error("回复资源清理失败 trace={}", trace, cleanup);
            }
        } catch (Error cleanup) {
            if (primary instanceof Error) {
                if (primary != cleanup)
                    primary.addSuppressed(cleanup);
            } else {
                if (primary != null && primary != cleanup)
                    cleanup.addSuppressed(primary);
                throw cleanup;
            }
        }
    }

    /**
     * 返回条目。
     *
     * @param target 当前操作使用的机器人消息上下文
     * @param plan 方案
     * @param status 状态
     * @param reason 原因
     * @return 条目
     */
    private DeliveryReport.Item item(BotMessageContext target, ResponsePlan plan, DeliveryStatus status,
        String reason) {
        return new DeliveryReport.Item(plan.logicalMessage(), plan.part(), target.botAccountId(), null, status, reason);
    }

    /**
     * 合并连续文本并校验待发送的附件。
     *
     * @param plans 计划集合
     * @param resources 资源集合
     * @param commandReply 当前回复是否由命令产生
     * @return 匹配到的响应方案列表
     */
    private List<ResponsePlan> prepare(List<ResponsePlan> plans, Set<CommandAttachment> resources, boolean commandReply) {
        List<ResponsePlan> prepared = new ArrayList<>();
        for (ResponsePlan plan : plans) {
            List<ReplyBlock> blocks = new ArrayList<>();
            StringBuilder text = new StringBuilder();
            for (ReplyBlock block : plan.blocks()) {
                if (block instanceof Text part) {
                    if (CharSequenceUtil.isNotEmpty(text))
                        text.append('\n');
                    text.append(part.content());
                } else {
                    flushText(blocks, text);
                    blocks.add(block);
                }
                CommandAttachment commandAttachment = switch (block) {
                    case Image image -> image.resource();
                    case File file -> file.resource();
                    default -> null;
                };
                if (commandAttachment != null) {
                    resources.add(commandAttachment);
                    validateResource(commandAttachment, block instanceof ReplyBlock.Image, commandReply);
                }
            }
            flushText(blocks, text);
            prepared.add(new ResponsePlan(plan.logicalMessage(), 0, blocks, plan.actions(), plan.mentionUserId(),
                plan.composition(), plan.plainMarkdown()));
        }
        return List.copyOf(prepared);
    }

    /**
     * 将逻辑模板数据渲染成可投递的内容块。
     *
     * @param origin 源站
     * @param command 命令
     * @param result 当前操作使用的命令结果
     * @param resources 资源集合
     * @return 包含业务状态和待回复内容的命令结果
     */
    private CommandResult renderHtmlData(BotMessageContext origin, RuntimeCommand command, CommandResult result,
        Set<CommandAttachment> resources) {
        ReplyBlock.HtmlData<?> dataBlock = htmlData(result);
        if (dataBlock == null)
            return result;
        String trace = origin.traceId();
        String code = command.descriptor().code();
        CommandTemplateProvider commandTemplateProvider = templateProvider.getIfAvailable();
        if (commandTemplateProvider == null)
            return textFallback(result, dataBlock);
        long themeId =
            origin.isGroupMessage() ? groupResolver.resolve(origin).map(group -> group.group().getTemplateThemeId())
                .orElse(CommandTemplateConstants.DEFAULT_THEME_ID) : CommandTemplateConstants.DEFAULT_THEME_ID;
        CommandTemplateDTO template = commandTemplateProvider.find(themeId, code, dataBlock.scene()).orElse(null);
        if (template == null) {
            log.info("回复场景缺少模板，使用文字 trace={} 命令={} 场景={}", trace, code, dataBlock.scene().code());
            return textFallback(result, dataBlock);
        }

        BotImageRenderer renderer = imageRendererProvider.getIfAvailable();
        if (renderer == null)
            return textFallback(result, dataBlock);
        log.info("开始渲染回复图片 trace={} 命令={} 场景={} 模板={}", trace, code, dataBlock.scene().code(), template.code());
        long started = System.nanoTime();
        try {
            Map<String, Object> data = displayData(dataBlock.data());
            RenderedCommandImage rendered = null;
            for (CommandImageCache commandImageCache : imageCaches) {
                Optional<RenderedCommandImage> cached =
                    commandImageCache.renderIfSupported(command, template, data, renderer);
                if (cached.isPresent()) {
                    rendered = cached.get();
                    break;
                }
            }
            if (rendered == null)
                rendered = renderer.renderHtml(template.html(), data);
            ReplyBlock.Image image = image(rendered.content());
            resources.add(image.resource());
            validateResource(image.resource(), true, true);
            log.info("回复图片就绪 trace={} 命令={} 模板={} 字节数={} 素材齐全={} 耗时ms={}", trace, code, template.code(),
                rendered.content().length, rendered.assetsComplete(),
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
            return replaceHtmlData(result, List.of(image));
        } catch (RuntimeException failure) {
            log.warn("回复图片渲染失败，使用文字 trace={} 命令={} 模板={}", trace, code, template.code(), failure);
            return textFallback(result, dataBlock);
        }
    }

    /**
     * 返回HTML 模板数据。
     *
     * @param result 当前操作使用的命令结果
     * @return HTML 模板数据
     */
    private ReplyBlock.HtmlData<?> htmlData(CommandResult result) {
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
    private CommandResult textFallback(CommandResult result, ReplyBlock.HtmlData<?> block) {
        String formatted = block.plainText();
        if (CharSequenceUtil.isBlank(formatted))
            formatted = dataTextFormatter.format(block.data(), null);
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
     * 返回图像。
     *
     * @param bytes 字节
     * @return 图像
     */
    private ReplyBlock.Image image(byte[] bytes) {
        if (bytes.length > limits.getMaxImageBytes())
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Rendered image limit exceeded");
        return new ReplyBlock.Image(new CommandAttachment("reply.png", "image/png", bytes));
    }

    /**
     * 检查回复资源是否能按当前发送方式交付。
     *
     * @param resource 资源
     * @param image 图像
     * @param commandReply 是否应用命令图片的高宽比上限
     */
    private void validateResource(CommandAttachment resource, boolean image, boolean commandReply) {
        try {
            long maximum = image ? limits.getMaxImageBytes() : limits.getMaxFileBytes();
            if (resource.toBotFile().size() > maximum)
                throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Reply resource limit exceeded");
            if (image)
                validateImage(resource, commandReply);
        } catch (IOException exception) {
            throw new UncheckedIOException("Reply resource is unavailable", exception);
        }
    }

    /**
     * 校验图像。
     *
     * @param resource 资源
     * @param commandReply 是否应用命令图片的高宽比上限
     * @throws IOException 发生读取、写入或传输错误
     */
    private void validateImage(CommandAttachment resource, boolean commandReply) throws IOException {
        // 仅探测图像头，不为检查像素数解码整张图片，避免小文件触发巨大像素分配。
        try (InputStream stream = resource.toBotFile().openStream();
            ImageInputStream imageInputStream = ImageIO.createImageInputStream(stream)) {
            if (imageInputStream == null)
                throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Reply image is unreadable");
            Iterator<ImageReader> readers = ImageIO.getImageReaders(imageInputStream);
            if (!readers.hasNext())
                throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Reply image format is unsupported");
            ImageReader imageReader = readers.next();
            try {
                imageReader.setInput(imageInputStream, true, true);
                int width = imageReader.getWidth(0);
                int height = imageReader.getHeight(0);
                long pixels = (long)width * height;
                if (pixels <= 0 || pixels > limits.getMaxImagePixels()) {
                    throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID,
                        "Reply image pixel limit exceeded");
                }
                if (commandReply && RenderedCommandImage.exceedsReplyAspectRatio(width, height))
                    throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Command image aspect ratio limit exceeded");
            } finally {
                imageReader.dispose();
            }
        }
    }

    /**
     * 整理展示用的数据。
     *
     * @param source 来源
     * @return 按键组织的对象映射
     */
    private Map<String, Object> displayData(Object source) {
        Object value = jsonObjectMapper.convertValue(source, Object.class);
        if (value instanceof Map<?, ?>)
            return jsonObjectMapper.convertValue(value, new TypeReference<>() {});
        return Map.of("items", value);
    }

    /**
     * 把积累的文本写入回复计划，并清空临时缓冲。
     *
     * @param blocks 内容块
     * @param text 文本
     */
    private void flushText(List<ReplyBlock> blocks, StringBuilder text) {
        if (CharSequenceUtil.isEmpty(text))
            return;
        if (text.length() > limits.getMaxTextCharacters())
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Rendered text limit exceeded");
        blocks.add(new ReplyBlock.Text(text.toString()));
        text.setLength(0);
    }
}
