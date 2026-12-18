package com.nnm.bot.core.plugin.response;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.channel.constant.BotChannelErrorCode;
import com.nnm.bot.core.config.ReplyProperties;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.messaging.model.BotMessageSendPermit;
import com.nnm.bot.core.messaging.model.PreparedBotMessage;
import com.nnm.bot.core.metrics.BotMetrics;
import com.nnm.bot.core.plugin.CommandLog;
import com.nnm.bot.core.plugin.api.CommandAttachment;
import com.nnm.bot.core.plugin.api.CommandExecutionConfigurationDTO;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock.File;
import com.nnm.bot.core.plugin.api.ReplyBlock.Image;
import com.nnm.bot.core.plugin.api.ReplyBlock.Text;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.CommandDeliveryConstants.DeliveryStatus;
import com.nnm.bot.core.plugin.constant.CommandDeliveryConstants.ReplyStage;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import com.nnm.bot.core.plugin.registry.RuntimeCommand;
import com.nnm.bot.core.plugin.response.CommandReplyRouter.Selection;
import com.nnm.bot.core.plugin.response.DeliveryReport.Item;
import com.nnm.bot.core.plugin.response.receipt.DeliveryReceiptContextDTO;
import com.nnm.bot.core.plugin.response.receipt.DeliveryReceiptService;
import com.nnm.bot.core.resource.ResourceScope;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** 规划、准备并投递命令回复，同时收敛资源清理与发送结果。 */
@Slf4j
@Component
public class CommandResponseDispatcher {
    /** 可选的本机运行指标。 */
    @Autowired(required = false)
    private MeterRegistry meterRegistry;

    /** 执行具体平台的消息创建请求。 */
    @Resource
    private ReplyDeliveryExecutor replyDeliveryExecutor;
    /** 生成回复报告并处理未知回执。 */
    @Resource
    private DeliveryReceiptService deliveryReceiptService;
    /** 规划渠道之前渲染模板，保留原始内容以支持文字降级。 */
    @Resource
    private CommandReplyRenderer commandReplyRenderer;
    /** 选择回复原消息或授权的主动发送目标。 */
    @Resource
    private CommandReplyRouter commandReplyRouter;
    /** 按渠道能力和展示策略规划消息分组。 */
    @Resource
    private ReplyPlanner replyPlanner;
    /** 将关联命令追加到可交互回复中。 */
    @Resource
    private RelatedActionAppender relatedActionAppender;
    /** 提供回复大小、像素与资源边界。 */
    @Resource
    private ReplyProperties replyProperties;

    /**
     * 为普通命令结果创建独立资源作用域并完成回复派发。
     *
     * @param invocation 本次命令及其触发词和参数
     * @param command 当前运行时命令
     * @param result 命令结果
     * @return 每项回复的投递状态
     */
    public DeliveryReport dispatch(CommandInvocation invocation, RuntimeCommand command, CommandResult result) {
        return dispatch(invocation, command, result, new ResourceScope());
    }

    /** 使用调用入口的资源作用域，覆盖结算替换附件与最终回复产生的资源。 */
    public DeliveryReport dispatch(CommandInvocation invocation, RuntimeCommand command, CommandResult result,
        ResourceScope resources) {
        return dispatch(invocation.context(), invocation, command, command.configuration(), result, resources);
    }

    /**
     * 通过相同渠道能力与资源约束发送系统通知文本。
     *
     * @param context 目标消息上下文
     * @param message 通知内容
     */
    public void dispatchNotice(BotMessageContext context, String message) {
        if (message != null && !CharSequenceUtil.isBlank(message)) {
            dispatch(context, null, null, CommandExecutionConfigurationDTO.defaults(), CommandResult.text(message),
                new ResourceScope());
        }
    }

    /**
     * 派发投递结果。
     *
     * @param origin 源站
     * @param invocation 本次命令调用；系统通知为空
     * @param runtimeCommand 运行时命令
     * @param configuration 配置
     * @param commandResult 命令结果
     * @param scope 作用域
     * @return 投递结果
     */
    private DeliveryReport dispatch(BotMessageContext origin, CommandInvocation invocation,
        RuntimeCommand runtimeCommand, CommandExecutionConfigurationDTO configuration, CommandResult commandResult,
        ResourceScope scope) {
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
        ReplyResourceValidator validator = new ReplyResourceValidator(replyProperties, runtimeCommand != null);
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
                commandResult =
                    commandReplyRenderer.renderHtmlData(invocation, runtimeCommand, content, resources, validator);
            resources.addAll(commandResult.resources());
            stage = ReplyStage.ROUTE;
            routeStarted = System.nanoTime();
            try {
                selection = commandReplyRouter.select(origin,
                    runtimeCommand == null ? null : runtimeCommand.descriptor(), configuration, commandResult);
            } catch (BusinessException unavailable) {
                // 只有尚未准备发送、且本次确实生成了场景图片时，才重新按文字规划渠道。
                if (unavailable.getCode() != BotChannelErrorCode.REPLY_INSTANCE_UNAVAILABLE.getCode()
                    || commandReplyRenderer.htmlData(content) == null
                    || commandResult.resources().equals(content.resources()))
                    throw unavailable;
                ReplyBlock.HtmlData<?> data = commandReplyRenderer.htmlData(content);
                selection = commandReplyRouter.select(origin, runtimeCommand.descriptor(), configuration,
                    commandReplyRenderer.textFallback(content, data));
            }
            botMessageContext = selection.context();
            permits = selection.permits();
            prepared = replyPlanner.compile(botMessageContext, prepare(selection.plans(), resources, validator));
            if (permits.size() < prepared.size())
                throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "回复发送许可不足以覆盖已准备的消息");
            log.info("回复已选定渠道 trace={} 命令={} 渠道={} 机器人={} 会话={} 消息数={}", trace, commandCode,
                botMessageContext.platform(), botMessageContext.botAccountId(), botMessageContext.scope(),
                prepared.size());
            stage = ReplyStage.PREPARE;
            prepareStarted = System.nanoTime();
            for (int index = 0; index < prepared.size(); index++) {
                ResponsePlan plan = prepared.get(index);
                commandReplyRouter.validate(selection, runtimeCommand == null ? null : runtimeCommand.descriptor());
                log.info("准备渠道素材 trace={} 命令={} 渠道={} 第{}条 内容类型={}", trace, commandCode, botMessageContext.platform(),
                    index + 1, plan.blocks().stream().map(block -> block.getClass().getSimpleName()).toList());
                transmissions.add(replyDeliveryExecutor.prepare(botMessageContext, plan, permits.get(index)));
            }
            stage = ReplyStage.SEND;
            sendStarted = System.nanoTime();
            for (int index = 0; index < prepared.size(); index++) {
                // 准备耗时可能跨越 owner/配置变更；检查失败属于未提交，不是结果未知。
                commandReplyRouter.validate(selection, runtimeCommand == null ? null : runtimeCommand.descriptor());
                attempted = index;
                log.info("向渠道发送回复 trace={} 命令={} 渠道={} 第{}条", trace, commandCode, botMessageContext.platform(),
                    index + 1);
                Item accepted = replyDeliveryExecutor.send(transmissions.get(index), prepared.get(index),
                    botMessageContext.botAccountId());
                items.add(accepted);
                log.info("渠道已确认回复 trace={} 命令={} 渠道={} 出站回执={}", trace, commandCode, botMessageContext.platform(),
                    CommandLog.receiptKey(accepted.platformMessageId()));
                attempted = -1;
            }
        } catch (RuntimeException exception) {
            primary = failure = exception;
            if (prepared.isEmpty()) {
                items.add(new DeliveryReport.Item(0, 0, botMessageContext.botAccountId(), null, DeliveryStatus.NOT_SENT,
                    exception.getMessage()));
            } else {
                for (int i = items.size(); i < prepared.size(); i++) {
                    DeliveryStatus status = deliveryReceiptService.failureStatus(i == attempted, exception);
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
        DeliveryReport report =
            deliveryReceiptService.finish(receiptContext, items, prepared, cleanupFailures, failure);
        long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
        BotMetrics.event(meterRegistry, failure == null ? "delivery.success" : "delivery.failure");
        if (failure != null) {
            log.warn("回复投递失败 trace={} 命令={} 渠道={} 阶段={} 结果={} 原因={} 耗时ms={} 清理失败数={}", trace, commandCode,
                botMessageContext.platform(), stage.getLabel(), report.outcome().getLabel(), CommandLog.reason(failure),
                elapsed, cleanupFailures.size());
            throw new ReplyDeliveryException(report, failure);
        }
        String channel = botMessageContext.platform().name();
        BotMetrics.duration(meterRegistry, "prepare." + channel, sendStarted - prepareStarted);
        BotMetrics.duration(meterRegistry, "send." + channel, cleanupStarted - sendStarted);
        BotMetrics.duration(meterRegistry, "cleanup", System.nanoTime() - cleanupStarted);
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
    private List<ResponsePlan> prepare(List<ResponsePlan> plans, Set<CommandAttachment> resources,
        ReplyResourceValidator replyResourceValidator) {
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
                    replyResourceValidator.validate(commandAttachment, block instanceof ReplyBlock.Image);
                }
            }
            flushText(blocks, text);
            prepared.add(new ResponsePlan(plan.logicalMessage(), 0, blocks, plan.actions(), plan.mentionUserId(),
                plan.composition(), plan.plainMarkdown()));
        }
        return List.copyOf(prepared);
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
        if (text.length() > replyProperties.getMaxTextCharacters())
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Rendered text limit exceeded");
        blocks.add(new ReplyBlock.Text(text.toString()));
        text.setLength(0);
    }
}
