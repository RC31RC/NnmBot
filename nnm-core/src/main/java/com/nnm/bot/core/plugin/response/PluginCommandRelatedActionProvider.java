package com.nnm.bot.core.plugin.response;

import com.nnm.bot.core.messaging.constant.BotMessageConstants.CommandDisplay;
import com.nnm.bot.core.messaging.constant.BotMessageConstants;
import com.nnm.bot.core.messaging.model.RelatedCommand;
import com.nnm.bot.core.messaging.render.ButtonLayout;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandPage;
import com.nnm.bot.core.plugin.api.PagedCommand;
import com.nnm.bot.core.plugin.api.ReplyAction;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.core.plugin.registry.CommandRegistry;
import com.nnm.bot.core.plugin.registry.RuntimeCommand;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** 群内按钮对所有人可见。这里只编译命令声明，点击时由命令执行链按点击者的身份鉴权。 */
@Slf4j
@Component
public class PluginCommandRelatedActionProvider implements CommandRelatedActionProvider {
    /** 读取目标命令的当前触发词、匹配方式和启用状态。 */
    @Resource
    private CommandRegistry commandRegistry;

    /** 跳过已下线或无法按声明组装的目标，不预先查询成员、积分或角色。 */
    @Override
    public List<ReplyAction> actions(CommandInvocation invocation, List<RelatedCommand> related) {
        if (related.isEmpty())
            return List.of();
        List<ReplyAction> actions = new ArrayList<>();
        for (RelatedCommand link : related) {
            RuntimeCommand runtimeCommand = commandRegistry.command(link.targetCode()).orElse(null);
            if (runtimeCommand == null || !runtimeCommand.configuration().enabled()) {
                log.debug("跳过导航 目标={} 原因=未注册或已停用", link.targetCode());
                continue;
            }
            String trigger = runtimeCommand.descriptor().replyTrigger(invocation);
            StringBuilder text = new StringBuilder(trigger);
            for (RelatedCommand.Argument argument : link.arguments())
                text.append(' ').append(argument.value());
            String value = text.toString();
            // 精确命令只有实现 PagedCommand 后才允许独立的页码后缀，与入站注册表规则保持一致。
            if (runtimeCommand.descriptor().matchType() == MatchType.EXACT && !link.arguments().isEmpty()
                && (!(runtimeCommand.plugin() instanceof PagedCommand)
                    || !trigger.equals(CommandPage.withoutSuffix(value)))) {
                log.warn("跳过导航 目标={} 原因=精确匹配命令不接受该参数", link.targetCode());
                continue;
            }
            String label = link.display() == CommandDisplay.MENU_WITH_TRIGGER
                ? ButtonLayout.actionLabel(trigger, link.title()) : link.title();
            if (value.length() > BotMessageConstants.MAX_COMMAND_ACTION_LENGTH
                || label.length() > BotMessageConstants.MAX_BUTTON_LABEL_LENGTH
                || label.chars().anyMatch(Character::isISOControl)) {
                log.debug("跳过导航 目标={} 原因=操作无法完整呈现", link.targetCode());
                continue;
            }
            actions.add(new ReplyAction.Command(label, value, link.display()));
        }
        return List.copyOf(actions);
    }
}
