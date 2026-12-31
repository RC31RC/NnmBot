package com.nnm.bot.core.plugin.execution;

import cn.hutool.core.util.StrUtil;
import com.nnm.bot.common.error.ExceptionCause;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.runtime.ClusterBotRuntime;
import com.nnm.bot.core.messaging.exception.BotMessageDiagnostics;
import com.nnm.bot.core.messaging.model.BotIncomingAttachment;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.metrics.BotMetrics;
import com.nnm.bot.core.plugin.CommandLog;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock.HtmlData;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandInputMode;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.FailurePropagation;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.core.plugin.execution.advice.BotExceptionResolver;
import com.nnm.bot.core.plugin.execution.advice.BotFailureDecision;
import com.nnm.bot.core.plugin.execution.advice.BotFailureReply;
import com.nnm.bot.core.plugin.registry.CommandRegistry;
import com.nnm.bot.core.plugin.registry.RuntimeCommand;
import com.nnm.bot.core.plugin.response.CommandResponseDispatcher;
import com.nnm.bot.core.plugin.response.ReplyDeliveryException;
import com.nnm.bot.core.resource.ResourceScope;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.Assert;

import java.util.Objects;
import java.util.List;
import java.util.concurrent.TimeUnit;
import com.nnm.bot.core.plugin.execution.CommandMatch;
import java.util.Optional;

/**
 * 机器人消息的命令入口。
 *
 * <p>
 * 校验最新命令配置并调用事务管线；事务完成后统一转换拒绝/异常、渲染和投递。 命令一旦匹配，不论成功与否都不继续交给其他插件重复处理。
 * </p>
 */
@Slf4j
@Component
public class CommandDispatcher {
    /** 可选的本机运行指标。 */
    @Autowired(required = false)
    private MeterRegistry meterRegistry;

    /** 执行前重新读取命令配置，避免排队中的任务继续使用过期规则。 */
    @Resource
    private CommandRegistry commandRegistry;
    /** 承担准入检查、输入准备、积分处理及命令调用。 */
    @Resource
    private CommandExecutionPipeline commandExecutionPipeline;
    /** 接收业务结果，负责展示、选路和投递。 */
    @Resource
    private CommandResponseDispatcher commandResponseDispatcher;
    /** 将可预期的执行失败转换为可回送的命令提示。 */
    @Resource
    private BotExceptionResolver botExceptionResolver;
    /** 处理同一逻辑群中的跨渠道命令认领。 */
    @Resource
    private GroupCommandCoordinator groupCommandCoordinator;
    /** 在执行和回复前检查当前进程是否仍拥有来源连接。 */
    @Resource
    private ClusterBotRuntime clusterBotRuntime;

    /**
     * 同步处理已匹配命令；正常业务拒绝转换为提示，未知异常保留原始失败。
     *
     * @param call 已匹配命令及输入模式；不重新匹配或交给其他插件
     */
    public void dispatch(CommandCall<?> call) {
        Assert.state(!TransactionSynchronizationManager.isActualTransactionActive(), "命令分派入口不能处于调用方事务中，准备和发送必须在写事务之外");
        // 作用域在事务代理之外，最终提交失败也会进入同一资源清理边界。
        try (ResourceScope resources = new ResourceScope()) {
            dispatch(call, resources);
        }
    }

    /** 在当前调用资源作用域中完成准入、准备、事务执行和回复。 */
    private void dispatch(CommandCall<?> call, ResourceScope resources) {
        Objects.requireNonNull(call, "call must not be null");
        CommandMatch match = call.match();
        Assert.state(!match.invocation().context().isMcpCommand(), "工具不能进入渠道派发");
        BotMessageContext botMessageContext = match.invocation().context();
        BotChannelKey channel = new BotChannelKey(botMessageContext.platform(), botMessageContext.botAccountId());
        String trace = botMessageContext.traceId();
        String command = match.invocation().commandCode();
        long started = System.nanoTime();
        // 只按稳定命令码读取最新配置，不重新匹配消息；排队期间禁用/删除必须立即生效。
        RuntimeCommand current = commandRegistry.command(command).orElse(null);
        if (current == null) {
            log.info("命令未执行 trace={} 命令={} 原因=命令配置已移除", trace, command);
            return;
        }
        match = new CommandMatch(current, match.invocation());
        log.info("命令准入检查 trace={} 命令={} 入站回执={}", trace, command,
            CommandLog.receiptKey(GroupCommandCoordinator.nativeIdentity(botMessageContext)));
        CommandExecutionOutcome outcome;
        long businessStarted;
        try {
            // 本地排队期间连接可能失去所有权，开始执行前必须再次校验。
            if (!clusterBotRuntime.isLocalOwner(channel)) {
                log.warn("命令未执行 trace={} 命令={} 原因=本节点已失去机器人连接所有权", trace, command);
                return;
            }
            if (groupCommandCoordinator != null) {
                if (groupCommandCoordinator.isReplay(botMessageContext)) {
                    log.info("命令未执行 trace={} 命令={} 原因=重复收到同一平台消息", trace, command);
                    return;
                }
                Optional<CommandMatch> preparedMatch = groupCommandCoordinator.prepare(match);
                if (preparedMatch.isEmpty()) {
                    log.info("命令未执行 trace={} 命令={} 原因=来源群组未绑定启用的逻辑群组", trace, command);
                    return;
                }
                match = preparedMatch.get();
                if (groupCommandCoordinator.shouldIgnore(match)) {
                    log.info("命令未执行 trace={} 命令={} 原因=跨平台身份或群组绑定回执无效", trace, command);
                    return;
                }
                match = groupCommandCoordinator.observe(match);
            }
            HtmlData<?> usage = missingInputUsage(call, match);
            if (usage != null) {
                if (!commandExecutionPipeline.admitFunctionDescription(match))
                    return;
                log.info("发送命令功能说明 trace={} 命令={}", trace, command);
                commandResponseDispatcher.dispatch(match.invocation(), match.command(),
                    CommandResult.interaction(List.of(usage)), resources);
                return;
            }
            businessStarted = System.nanoTime();
            outcome = executeAdmittedCommand(call, match, channel, resources);
        } catch (RuntimeException failure) {
            handleExecutionFailure(match, resources, failure);
            return;
        }
        // 事务代理已提交业务或回滚交互预扣，渲染、平台 I/O 和回执处理都在事务之外。
        if (outcome == null)
            return;
        BotMetrics.duration(meterRegistry, "business", System.nanoTime() - businessStarted);
        log.info("业务处理完成，交给回复处理器 trace={} 命令={} 回复段数={} 业务耗时ms={}", trace, command, outcome.result().blocks().size(),
            TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - businessStarted));
        commandResponseDispatcher.dispatch(match.invocation(), outcome.command(), outcome.result(), resources);
        log.info("命令流程结束 trace={} 命令={} 总耗时ms={}", trace, command,
            TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
    }

    /**
     * 仅接受已授权的 MCP 子调用。每次执行认领独立回执，结果由调用方在资源关闭前提取，禁止发送到渠道。
     */
    public CommandResult executeTool(CommandCall<?> call, ResourceScope resources) {
        Assert.state(!TransactionSynchronizationManager.isActualTransactionActive(), "工具不能加入外层事务");
        CommandMatch match = call.match();
        BotMessageContext context = match.invocation().context();
        BotChannelKey channel = new BotChannelKey(context.platform(), context.botAccountId());
        // MCP 的回程是本轮 HTTP 响应。连接归属和普通群消息选路只约束渠道入口。
        Assert.state(context.isMcpCommand(), "工具入口需要受托命令上下文");
        CommandExecutionOutcome outcome = executeAdmittedCommand(call, match, channel, resources);
        return outcome == null ? null : outcome.result();
    }

    /** 两类入口共用准入、参数准备、所有权复核、读写分流和积分事务。 */
    private CommandExecutionOutcome executeAdmittedCommand(CommandCall<?> call, CommandMatch match,
        BotChannelKey channel, ResourceScope resources) {
        String command = match.invocation().commandCode();
        String trace = match.invocation().context().traceId();
        CommandExecutionOutcome outcome;
        if (!commandExecutionPipeline.admit(match))
            return null;
        long preparationStarted = System.nanoTime();
        commandExecutionPipeline.checkCostAvailability(match);
        PreparedCommand<?> prepared = PreparedCommand.prepare(call.withMatch(match));
        // 准备期间连接可能转移；丢失所有权时不进入扣费及业务写事务。
        if (!match.invocation().context().isMcpCommand() && !clusterBotRuntime.isLocalOwner(channel)) {
            log.warn("命令未执行 trace={} 命令={} 原因=参数准备期间连接所有权已转移", trace, command);
            return null;
        }
        log.info("开始执行业务 trace={} 命令={} 准备阶段耗时ms={}", trace, command,
            TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - preparationStarted));
        if (match.command().readOnly()) {
            if (!commandExecutionPipeline.admitReadOnlyExecution(prepared))
                return null;
            CommandResult commandResult = prepared.execute();
            // 未命中的查询没有回复或积分结算，也无需为此开启事务。
            if (commandResult == null) {
                log.info("命令业务未产生回复 trace={} 命令={}", trace, command);
                return null;
            }
            resources.addAll(commandResult.resources());
            if (!match.invocation().context().isMcpCommand() && !clusterBotRuntime.isLocalOwner(channel)) {
                log.warn("命令未结算 trace={} 命令={} 原因=只读执行期间连接所有权已转移", trace, command);
                return null;
            }
            outcome = commandExecutionPipeline.settleReadOnly(prepared, commandResult, resources);
        } else {
            outcome = commandExecutionPipeline.execute(prepared, resources);
        }
        return outcome;
    }

    /**
     * 返回缺失命令参数{@code Usage}。
     *
     * @param call {@code call}
     * @param match 匹配结果
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    private HtmlData<?> missingInputUsage(CommandCall<?> call, CommandMatch match) {
        if (call.input().mode() != CommandInputMode.TEXT || match.command().descriptor().matchType() != MatchType.PREFIX
            || StrUtil.isNotBlank(match.invocation().arguments()) || match.command().plugin().handlesEmptyArguments())
            return null;
        if (match.command().plugin().acceptsImageInput()
            && (match.invocation().attachments().stream().anyMatch(BotIncomingAttachment::isImage)
                || match.invocation().reference() != null))
            return null;
        return match.command().plugin().usage(match.invocation());
    }

    /** 业务事务代理退出后才映射回复；是否向外传播由异常语义决定，不由回复形态决定。 */
    private void handleExecutionFailure(CommandMatch match, ResourceScope resources, RuntimeException failure) {
        Throwable cause = ExceptionCause.unwrap(failure);
        // 空参说明也可能已经提交，任何 Advice 都不能再为这次调用发送替代回复。
        if (cause instanceof ReplyDeliveryException deliveryFailure)
            throw deliveryFailure;
        if (cause instanceof Error fatal)
            throw fatal;
        if (!(cause instanceof Exception exception))
            throw failure;
        String trace = match.invocation().context().traceId();
        log.warn("命令处理未完成 trace={} 命令={} 原因={}", trace, match.invocation().commandCode(),
            BotMessageDiagnostics.reason(exception));
        BotFailureDecision decision;
        try {
            decision = botExceptionResolver.resolve(exception);
        } catch (RuntimeException resolverFailure) {
            if (resolverFailure != failure)
                failure.addSuppressed(resolverFailure);
            log.error("命令异常回复映射失败 trace={} 命令={}", trace, match.invocation().commandCode(), resolverFailure);
            throw failure;
        }
        BotFailureReply reply = decision.reply();
        if (reply instanceof BotFailureReply.Command command) {
            commandResponseDispatcher.dispatch(match.invocation(), match.command(), command.result(), resources);
        } else if (reply instanceof BotFailureReply.Notice notice) {
            dispatchFailureNotice(match, notice.text(), failure);
        }
        // 回复映射发生在事务代理之后；该决策不改变事务代理已经做出的回滚决定。
        if (decision.propagation() == FailurePropagation.RETHROW)
            throw failure;
    }

    /**
     * 派发失败通知。
     *
     * @param match 匹配结果
     * @param message 消息
     * @param executionFailure 触发本次处理的异常或失败原因
     */
    private void dispatchFailureNotice(CommandMatch match, String message, RuntimeException executionFailure) {
        try {
            this.commandResponseDispatcher.dispatchNotice(match.invocation().context(), message);
        } catch (RuntimeException noticeFailure) {
            if (noticeFailure != executionFailure)
                executionFailure.addSuppressed(noticeFailure);
            log.warn("命令失败提示未送达 trace={} 命令={} 原因={}", match.invocation().context().traceId(),
                match.invocation().commandCode(), BotMessageDiagnostics.reason(noticeFailure));
        }
    }
}
