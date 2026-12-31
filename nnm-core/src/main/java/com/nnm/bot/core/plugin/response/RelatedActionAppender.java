package com.nnm.bot.core.plugin.response;

import cn.hutool.core.collection.CollUtil;
import com.nnm.bot.core.config.ReplyProperties;
import com.nnm.bot.core.messaging.constant.BotMessageConstants;
import com.nnm.bot.core.messaging.model.RelatedCommand;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyAction;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandResultStatus;
import com.nnm.bot.core.plugin.registry.RuntimeCommand;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/** 按命令配置解析可用的关联操作，交给回复规划选择按钮或文字。 */
@Slf4j
@Component
public class RelatedActionAppender {
    /** 解析已启用的关联命令，点击时由命令入口按实际点击者鉴权。 */
    @Resource
    private ObjectProvider<CommandRelatedActionProvider> commandRelatedActionProviderLookup;

    /** 限制一条命令回复的操作数量。 */
    @Resource
    private ReplyProperties replyProperties;

    /**
     * 将导航替换成可由回复规划器编排的操作，可选导航失败时保留业务正文。
     *
     * @param invocation 命令来源和实际命中词
     * @param runtimeCommand 运行时命令
     * @param commandResult 命令结果
     * @return 包含业务状态和待回复内容的命令结果
     */
    CommandResult resolve(CommandInvocation invocation, RuntimeCommand runtimeCommand, CommandResult commandResult) {
        if (commandResult.blocks().stream().noneMatch(ReplyBlock.Navigation.class::isInstance))
            return commandResult;
        CommandRelatedActionProvider actionProvider = commandRelatedActionProviderLookup.getIfAvailable();
        List<ReplyBlock> blocks = new ArrayList<>(commandResult.blocks().size());
        // 外部链接可能是查询结果本身，优先留足容量。命令按插件声明的顺序编排。
        int existingButtons = commandResult.blocks().stream().filter(ReplyBlock.Actions.class::isInstance)
            .map(ReplyBlock.Actions.class::cast).mapToInt(group -> group.items().size()).sum();
        int available = Math.max(0,
            Math.min(replyProperties.getMaxActions(), BotMessageConstants.MAX_KEYBOARD_BUTTONS) - existingButtons);
        Map<String, ReplyAction> resolved = new LinkedHashMap<>();
        for (ReplyBlock block : commandResult.blocks()) {
            if (!(block instanceof ReplyBlock.Navigation navigation)) {
                blocks.add(block);
                continue;
            }
            // 交互菜单可跨命令导航，例如从订阅菜单到个人列表。明确拒绝时只允许重试当前命令。
            List<RelatedCommand> commands =
                commandResult.status() != CommandResultStatus.REJECTED ? navigation.commands() : navigation.commands()
                    .stream().filter(link -> link.targetCode().equals(invocation.commandCode())).toList();
            if (actionProvider == null || !runtimeCommand.configuration().enabled() || commands.isEmpty()
                || resolved.size() >= available) {
                log.debug("跳过导航 命令={} 解析器可用={} 业务成功={} 剩余按钮数={}", invocation.commandCode(), actionProvider != null,
                    commandResult.successful(), available - resolved.size());
                continue;
            }
            List<ReplyAction> actions;
            try {
                actions = actionProvider.actions(invocation, commands);
            } catch (RuntimeException exception) {
                // 可选导航无法解析时继续发送原业务内容。
                log.warn("关联命令解析失败 command={}", runtimeCommand.descriptor().code(), exception);
                continue;
            }
            List<ReplyAction> resolvedNavigation = new ArrayList<>();
            for (ReplyAction action : CollUtil.emptyIfNull(actions)) {
                if (resolved.size() >= available)
                    break;
                if (resolved.putIfAbsent(action.value(), action) == null)
                    resolvedNavigation.add(action);
            }
            if (resolvedNavigation.size() < commands.size())
                log.info("导航精简 命令={} 声明={} 解析={} 容量={} 去重限额后={}", invocation.commandCode(), commands.size(),
                    CollUtil.size(actions), available, resolvedNavigation.size());
            if (!resolvedNavigation.isEmpty())
                blocks.add(new ReplyBlock.Actions(navigation.columns(), resolvedNavigation));
        }
        if (blocks.isEmpty())
            return commandResult.withBlocks(List.of(new ReplyBlock.Text("暂无可用的导航")));
        if (blocks.stream().allMatch(ReplyBlock.Actions.class::isInstance)) {
            return commandResult.withBlocks(
                resolved.values().stream().<ReplyBlock>map(action -> new ReplyBlock.Text(action.text())).toList());
        }
        return commandResult.withBlocks(blocks);
    }
}
