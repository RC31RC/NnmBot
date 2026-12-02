package com.nnm.bot.core.plugin.execution;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.http.HttpDiagnostics;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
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
import com.nnm.bot.core.plugin.constant.SystemCommandCodes;
import io.github.rdt.lock.RdtLock;
import jakarta.annotation.Resource;
import java.util.Locale;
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
    private ObjectProvider<CommandAccessPolicy> accessPolicyProvider;
    /** 准备完成后按稳定命令码复核最新配置，禁用或移除立即生效。 */
    @Resource
    private CommandRegistry registry;
    /** 冷却只在准入时消耗一次，事务内复核不再次申请。 */
    @Resource
    private CommandCooldownGuard cooldownGuard;
    /** 积分预扣与业务结果结算。 */
    @Resource
    private CommandCostGuard costGuard;
    /** 同群同机的文字轮次关联与原子认领。 */
    @Resource
    private GroupCommandCoordinator coordinator;

    /**
     * 在准备前检查权限并认领，防止同轮回执重复下载、查询引用或 OCR。
     *
     * @param match 已按现有文字规则关联的命令
     * @return 是否取得本次执行权；失败者不进入准备或业务事务
     */
    public boolean admit(CommandMatch match) {
        if (!claimAllowed(match))
            return false;
        BotMessageContext context = match.invocation().context();
        if (!cooldownGuard.tryAcquire(context, match.command().descriptor(),
            match.command().configuration().cooldownSeconds())) {
            skipped(match, "命令仍在冷却时间内");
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

    private boolean claimAllowed(CommandMatch match) {
        if (!allowed(match, false))
            return false;
        BotMessageContext context = match.invocation().context();
        if (coordinator != null && !coordinator.claim(context)) {
            skipped(match, "同一消息已经被认领");
            return false;
        }
        return true;
    }

    /**
     * 有准备任务时先读取积分可用性，避免必然失败的调用启动下载或计算。
     *
     * @param match 已通过命令准入的上下文
     */
    public void checkPreparation(CommandMatch match) {
        RuntimeCommand command = match.command();
        costGuard.checkPreparation(match.invocation().context(), command.descriptor(),
            command.configuration().policy().cost());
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
    public CommandExecutionOutcome execute(PreparedCommand<?, ?> prepared, ResourceScope resources) {
        CommandMatch initial = prepared.match();
        RuntimeCommand latest = registry.command(initial.invocation().commandCode()).orElse(null);
        if (latest == null || latest.plugin() != prepared.plugin()) {
            skipped(initial, "准备完成后发现命令配置已变更");
            return null;
        }
        CommandMatch match = new CommandMatch(latest, initial.invocation());
        // 准备可能耗时；只复核条件，不再次认领或消耗冷却。
        if (!allowed(match, prepared.taskExecuted()))
            return null;
        BotMessageContext context = match.invocation().context();
        CommandDescriptor descriptor = match.command().descriptor();
        CommandCostReservationDTO reservation =
            costGuard.reserve(context, descriptor, latest.configuration().policy().cost());
        if (reservation == null || !reservation.allowed()) {
            String message = reservation == null ? null : reservation.message();
            skipped(match, CharSequenceUtil.blankToDefault(message, "积分预扣未通过"));
            throw new CommandRejectedException(
                message == null || CharSequenceUtil.isBlank(message) ? null : CommandResult.rejected(message));
        }
        CommandResult result = prepared.execute();
        if (result != null)
            resources.addAll(result.resources());
        if (result == null || !result.successful())
            throw new CommandRejectedException(result);
        result = costGuard.commit(context, descriptor, reservation, result);
        if (result != null)
            resources.addAll(result.resources());
        if (result == null || !result.successful()) {
            throw new SystemException(CommandErrorCode.SETTLEMENT_INCONSISTENT, "积分结算必须返回成功的命令结果");
        }
        return new CommandExecutionOutcome(latest, result);
    }

    /** 检查当前实例和用户是否仍允许执行；不申请锁、扣费、认领或消耗冷却。 */
    private boolean allowed(CommandMatch match, boolean afterPreparation) {
        RuntimeCommand command = match.command();
        CommandExecutionConfigurationDTO configuration = command.configuration();
        if (!configuration.enabled()) {
            skipped(match, "命令未启用");
            return false;
        }
        if (coordinator != null && !coordinator.isSourceAllowed(match.invocation().context())) {
            skipped(match, "来源群组绑定已变更或停用");
            return false;
        }
        if (coordinator != null && afterPreparation && coordinator.shouldIgnoreAfterPreparation(match)) {
            skipped(match, "群组绑定或跨平台身份校验未通过");
            return false;
        }
        CommandAccessPolicy policy = accessPolicyProvider.getIfAvailable();
        if (policy == null) {
            boolean allowed = SystemCommandCodes.CAPABILITY_EXEMPT
                .contains(command.descriptor().code().strip().toLowerCase(Locale.ROOT));
            if (!allowed)
                skipped(match, "业务命令权限校验未配置");
            return allowed;
        }
        CommandAccessDecision decision =
            policy.check(match.invocation().context(), command.descriptor(), configuration);
        if (!decision.allowed()) {
            if (decision.error() != null) {
                throw new BusinessException(decision.error());
            }
            skipped(match, CharSequenceUtil.blankToDefault(decision.reason(), "命令访问权限校验未通过"));
        }
        return decision.allowed();
    }

    private void skipped(CommandMatch match, String reason) {
        log.info("命令未执行 trace={} 命令={} 原因={}", match.invocation().context().traceId(), match.invocation().commandCode(),
            HttpDiagnostics.safeFailureMessage(reason, null));
    }
}
