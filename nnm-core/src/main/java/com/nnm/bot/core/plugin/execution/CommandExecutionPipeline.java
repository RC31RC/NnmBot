package com.nnm.bot.core.plugin.execution;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandResultStatus;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.http.HttpDiagnostics;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandInputMode;
import com.nnm.bot.core.resource.ResourceScope;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.plugin.api.CommandAccessPolicy;
import com.nnm.bot.core.plugin.api.CommandCooldownGuard;
import com.nnm.bot.core.plugin.api.CommandCostGuard;
import com.nnm.bot.core.plugin.api.CommandAccessDecision;
import com.nnm.bot.core.plugin.api.CommandCostReservationDTO;
import com.nnm.bot.core.plugin.api.CommandDescriptor;
import com.nnm.bot.core.plugin.api.CommandExecutionConfigurationDTO;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.registry.RuntimeCommand;
import com.nnm.bot.core.plugin.registry.CommandRegistry;
import io.github.rdt.lock.RdtLock;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 命令执行边界：事务外准入和准备，事务内原子结算积分及业务写入。 */
@Slf4j
@Component
public class CommandExecutionPipeline {

    /** 权限实现由 admin 提供；core 独立运行时仅放行系统命令。 */
    @Resource
    private ObjectProvider<CommandAccessPolicy> commandAccessPolicyProvider;
    /** 准备完成后按稳定命令码复核最新配置，禁用或移除立即生效。 */
    @Resource
    private CommandRegistry commandRegistry;
    /** 冷却只在准入时消耗一次，事务内复核不再次申请。 */
    @Resource
    private CommandCooldownGuard commandCooldownGuard;
    /** 积分预扣与业务结果结算。 */
    @Resource
    private CommandCostGuard commandCostGuard;
    /** 同群同机的文字轮次关联与原子认领。 */
    @Resource
    private GroupCommandCoordinator groupCommandCoordinator;

    /**
     * 在准备前检查权限并认领，防止同轮回执重复下载、查询引用或 OCR。
     *
     * @param match 已按现有文字规则关联的命令
     * @return 是否取得本次执行权；失败者不进入准备或业务事务
     */
    public boolean admit(CommandMatch match) {
        if (!claimAllowed(match))
            return false;
        BotMessageContext botMessageContext = match.invocation().context();
        if (!commandCooldownGuard.tryAcquire(botMessageContext, match.command().descriptor(),
            match.command().configuration().cooldownSeconds())) {
            rejectOrSkip(match, CommandErrorCode.TOOL_COOLDOWN);
            return false;
        }
        return true;
    }

    /**
     * 说明图片沿用同一消息认领，避免多实例各回复一次。
     *
     * @param match 已关联回执的命令。
     * @return 当前实例有权限且取得本次说明回复权时为真。
     */
    public boolean admitFunctionDescription(CommandMatch match) {
        return claimAllowed(match);
    }

    /**
     * 在访问策略通过后尝试认领本次命令收据。
     *
     * @param match 匹配结果
     * @return 检查通过时返回 true
     */
    private boolean claimAllowed(CommandMatch match) {
        if (!allowed(match, false))
            return false;
        BotMessageContext context = match.invocation().context();
        if (groupCommandCoordinator != null && !groupCommandCoordinator.claim(context)) {
            rejectOrSkip(match, CommandErrorCode.TOOL_DUPLICATE);
            return false;
        }
        return true;
    }

    /**
     * 在准备或只读查询前检查积分，避免必然失败的调用执行耗时操作。
     *
     * @param match 已通过命令准入的上下文
     */
    public void checkCostAvailability(CommandMatch match) {
        RuntimeCommand runtimeCommand = match.command();
        commandCostGuard.checkCostAvailability(match.invocation().context(), runtimeCommand.descriptor(),
            runtimeCommand.configuration().policy().cost());
    }

    /**
     * 经 Spring 代理执行业务写事务，扣费、Plugin 写入与奖励共同提交或回滚。
     *
     * @param prepared 已完成事务外准备并绑定具体输入类型的命令
     * @param resources 调用入口拥有的资源，生命周期覆盖事务代理最终提交及回复发送
     * @return 用于投递的业务结果；准备期间配置失效时返回 null
     */
    @RdtLock
    @Transactional(rollbackFor = Exception.class)
    public CommandExecutionOutcome execute(PreparedCommand<?> prepared, ResourceScope resources) {
        CommandMatch match = currentMatch(prepared);
        if (match == null)
            return null;
        CommandCostReservationDTO reservation = reserve(match);
        CommandResult commandResult = prepared.execute();
        if (commandResult != null)
            resources.addAll(commandResult.resources());
        requireReply(commandResult);
        if (commandResult.status() == CommandResultStatus.INTERACTION) {
            // 写命令只能在成员锁内判断是否发生变更。事务代理在交付回执前撤销预扣和业务写入，
            // 不向异常处理器发送拒绝，也不产生一笔补偿流水。
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return new CommandExecutionOutcome(match.command(), commandResult);
        }
        return settle(match, reservation, commandResult, resources);
    }

    /**
     * 只读业务运行前复核命令配置及可用积分。余额和幂等性在结算时再次校验。
     *
     * @param prepared 本次命令和已补齐的输入
     * @return 是否可以开始只读处理
     */
    public boolean admitReadOnlyExecution(PreparedCommand<?> prepared) {
        CommandMatch match = currentMatch(prepared);
        if (match == null)
            return false;
        checkCostAvailability(match);
        return true;
    }

    /**
     * 只读命令已成功执行，使用短事务原子处理扣费和奖励。
     *
     * @param prepared 本次命令和已补齐的输入
     * @param result 事务外完成的只读结果
     * @param resources 调用入口拥有的资源
     * @return 当前配置允许时返回可投递结果
     */
    @RdtLock
    @Transactional(rollbackFor = Exception.class)
    public CommandExecutionOutcome settleReadOnly(PreparedCommand<?> prepared, CommandResult result,
        ResourceScope resources) {
        requireReply(result);
        CommandMatch match = currentMatch(prepared);
        if (match == null)
            return null;
        // 选择候选和翻页仍复核命令与成员权限，但不锁积分账户。
        if (result.status() == CommandResultStatus.INTERACTION)
            return new CommandExecutionOutcome(match.command(), result);
        return settle(match, reserve(match), result, resources);
    }

    /**
     * 按准备阶段获得的信息校对本次执行的命令匹配。
     *
     * @param prepared 预处理完成的
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    private CommandMatch currentMatch(PreparedCommand<?> prepared) {
        CommandMatch initial = prepared.match();
        RuntimeCommand latest = commandRegistry.command(initial.invocation().commandCode()).orElse(null);
        // 结构化输入和 MCP 的文本查询都可能携带已经确认的费用，准备期间变价须重新申请。
        boolean priceLocked = initial.invocation().context().isMcpCommand()
            || prepared.call().input().mode() == CommandInputMode.STRUCTURED;
        if (latest == null || latest.plugin() != prepared.plugin() || priceLocked
            && !latest.configuration().policy().cost().equals(initial.command().configuration().policy().cost())) {
            rejectOrSkip(initial, CommandErrorCode.TOOL_CHANGED);
            return null;
        }
        CommandMatch match = new CommandMatch(latest, initial.invocation());
        return allowed(match, true) ? match : null;
    }

    /**
     * 为已获准执行的命令取得积分结算需要的预留信息。
     *
     * @param match 匹配结果
     * @return 命令消耗积分预留
     */
    private CommandCostReservationDTO reserve(CommandMatch match) {
        RuntimeCommand command = match.command();
        CommandCostReservationDTO reservation = commandCostGuard.reserve(match.invocation().context(),
            command.descriptor(), command.configuration().policy().cost());
        if (reservation == null || !reservation.allowed()) {
            String message = reservation == null ? null : reservation.message();
            skipped(match, CharSequenceUtil.blankToDefault(message, "积分预扣未通过"));
            throw new CommandRejectedException(
                CharSequenceUtil.isBlank(message) ? null : CommandResult.rejected(message));
        }
        return reservation;
    }

    /**
     * 拒绝或缺少回复时通过原异常边界回滚。交互结果由读写分支各自处理。
     *
     * @param result 当前操作使用的命令结果
     */
    private static void requireReply(CommandResult result) {
        if (result == null || result.status() == CommandResultStatus.REJECTED)
            throw new CommandRejectedException(result);
    }

    /**
     * 按命令结果完成积分等业务状态的结算。
     *
     * @param match 匹配结果
     * @param reservation 预留
     * @param result 当前操作使用的命令结果
     * @param resources 资源集合
     * @return 命令执行结果
     */
    private CommandExecutionOutcome settle(CommandMatch match, CommandCostReservationDTO reservation,
        CommandResult result, ResourceScope resources) {
        CommandResult settled =
            commandCostGuard.commit(match.invocation().context(), match.command().descriptor(), reservation, result);
        if (settled != null)
            resources.addAll(settled.resources());
        if (settled == null || !settled.successful())
            throw new SystemException(CommandErrorCode.SETTLEMENT_INCONSISTENT, "积分结算必须返回成功的命令结果");
        return new CommandExecutionOutcome(match.command(), settled);
    }

    /** 检查当前实例和用户是否仍允许执行；不申请锁、扣费、认领或消耗冷却。 */
    private boolean allowed(CommandMatch match, boolean afterPreparation) {
        RuntimeCommand command = match.command();
        CommandExecutionConfigurationDTO configuration = command.configuration();
        if (!configuration.enabled()) {
            rejectOrSkip(match, CommandErrorCode.TOOL_DISABLED);
            return false;
        }
        if (groupCommandCoordinator != null && !groupCommandCoordinator.isSourceAllowed(match.invocation().context())) {
            rejectOrSkip(match, CommandErrorCode.TOOL_GROUP_DISABLED);
            return false;
        }
        if (!match.invocation().context().isMcpCommand() && groupCommandCoordinator != null && afterPreparation
            && groupCommandCoordinator.shouldIgnoreAfterPreparation(match)) {
            skipped(match, "群组绑定或跨平台身份校验未通过");
            return false;
        }
        CommandAccessPolicy commandAccessPolicy = commandAccessPolicyProvider.getIfAvailable();
        if (commandAccessPolicy == null) {
            rejectOrSkip(match, CommandErrorCode.TOOL_ACCESS_DENIED);
            return false;
        }
        CommandAccessDecision decision =
            commandAccessPolicy.check(match.invocation().context(), command.descriptor(), configuration);
        if (!decision.allowed()) {
            if (decision.error() != null) {
                throw new BusinessException(decision.error());
            }
            if (match.invocation().context().isMcpCommand())
                throw new BusinessException(CommandErrorCode.TOOL_ACCESS_DENIED);
            skipped(match, CharSequenceUtil.blankToDefault(decision.reason(), "命令访问权限校验未通过"));
        }
        return decision.allowed();
    }

    /** 工具拒绝必须传回确切原因。普通渠道继续静默跳过，避免多个机器人同时回复。 */
    private void rejectOrSkip(CommandMatch match, CommandErrorCode errorCode) {
        if (match.invocation().context().isMcpCommand())
            throw new BusinessException(errorCode);
        skipped(match, errorCode.getMessage());
    }

    /**
     * 处理{@code skipped}相关状态。
     *
     * @param match 匹配结果
     * @param reason 原因
     */
    private void skipped(CommandMatch match, String reason) {
        log.info("命令未执行 trace={} 命令={} 原因={}", match.invocation().context().traceId(), match.invocation().commandCode(),
            HttpDiagnostics.safeFailureMessage(reason, null));
    }
}
