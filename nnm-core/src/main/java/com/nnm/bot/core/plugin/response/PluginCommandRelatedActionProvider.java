package com.nnm.bot.core.plugin.response;

import com.nnm.bot.core.plugin.constant.CommandPresentationConstants;

import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.core.group.service.BotGroupCommandContextResolver;
import com.nnm.bot.core.group.service.BotGroupMemberIdentityResolver;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.plugin.api.CommandAccessPolicy;
import com.nnm.bot.core.plugin.api.RelatedCommand;
import com.nnm.bot.core.plugin.api.ReplyAction;
import com.nnm.bot.core.plugin.registry.RuntimeCommand;
import com.nnm.bot.core.plugin.registry.CommandRegistry;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;
import com.nnm.bot.core.group.service.BotGroupCommandContext;
import java.util.Optional;

/** 将当前回复中的导航目标解析为命令；目标命令仍按实际身份逐项校验。 */
@Component
public class PluginCommandRelatedActionProvider implements CommandRelatedActionProvider {
    @Resource
    private CommandRegistry commandRegistry;
    @Resource
    private CommandAccessPolicy commandAccessPolicy;
    @Resource
    private BotGroupCommandContextResolver botGroupCommandContextResolver;
    @Resource
    private BotGroupMemberIdentityResolver botGroupMemberIdentityResolver;

    /**
     * 提供当前场景可用的交互操作。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param current 当前
     * @param related 关联
     * @return 当前场景可用的交互操作
     */
    @Override
    public List<ReplyAction> actions(BotMessageContext context, RuntimeCommand current, List<RelatedCommand> related) {
        if (context == null || related.isEmpty() || !current.configuration().enabled() || !groupAvailable(context))
            return List.of();
        List<ReplyAction> actions = new ArrayList<>();
        for (RelatedCommand link : related) {
            RuntimeCommand runtimeCommand = commandRegistry.command(link.targetCode()).orElse(null);
            if (runtimeCommand == null || !runtimeCommand.configuration().enabled()
                || !commandAccessPolicy.allowed(context, runtimeCommand.descriptor(), runtimeCommand.configuration()))
                continue;
            String trigger = runtimeCommand.descriptor().code().equals(current.descriptor().code())
                ? runtimeCommand.descriptor().name() : runtimeCommand.descriptor().lookupTriggers().getFirst().name();
            if (runtimeCommand.descriptor().matchType() == MatchType.EXACT && !link.arguments().isEmpty())
                continue;
            StringBuilder text = new StringBuilder(trigger);
            for (RelatedCommand.Argument argument : link.arguments())
                text.append(' ').append(argument.value());
            if (text.length() <= CommandPresentationConstants.MAX_RELATED_ACTION_TEXT_LENGTH)
                actions.add(new ReplyAction.Command(link.title(), text.toString(), false));
        }
        return List.copyOf(actions);
    }

    /**
     * 检查组可用是否满足条件。
     *
     * @param botMessageContext 机器人消息上下文
     * @return 检查通过时返回 true
     */
    private boolean groupAvailable(BotMessageContext botMessageContext) {
        if (!botMessageContext.isGroupMessage())
            return true;
        Optional<BotGroupCommandContext> scope = botGroupCommandContextResolver.resolve(botMessageContext);
        return scope.isPresent()
            && botGroupMemberIdentityResolver.findByContext(scope.get().group().getId(), botMessageContext)
                .filter(member -> !member.isEnabled()).isEmpty();
    }
}
