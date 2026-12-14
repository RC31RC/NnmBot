package com.nnm.bot.core.plugin.response;

import cn.hutool.core.collection.CollUtil;
import com.nnm.bot.core.config.ReplyProperties;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.api.ReplyAction;
import com.nnm.bot.core.plugin.registry.RuntimeCommand;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 按命令配置解析可用的关联操作，交给回复规划选择按钮或文字。 */
@Slf4j
@Component
public class RelatedActionAppender {
    /** 一条消息可编排的按钮总数上限。 */
    private static final int MAX_BUTTONS = 25;

    /** 为当前命令提供已通过权限校验的关联操作。 */
    @Resource
    private ObjectProvider<CommandRelatedActionProvider> objectProvider;

    /** 限制一条命令回复的操作数量。 */
    @Resource
    private ReplyProperties limits;

    /** 初始化关联交互{@code Appender}持有的状态与依赖。 */
    RelatedActionAppender() {}

    /**
     * 初始化关联交互{@code Appender}持有的状态与依赖。
     *
     * @param provider 提供器
     * @param limits 上限
     */
    RelatedActionAppender(ObjectProvider<CommandRelatedActionProvider> provider, ReplyProperties limits) {
        this.objectProvider = provider;
        this.limits = limits;
    }

    /**
     * 将导航替换成可由回复规划器编排的操作，可选导航失败时保留业务正文。
     *
     * @param origin 命令来源及发起者上下文
     * @param runtimeCommand 运行时命令
     * @param commandResult 命令结果
     * @return 包含业务状态和待回复内容的命令结果
     */
    CommandResult resolve(BotMessageContext origin, RuntimeCommand runtimeCommand, CommandResult commandResult) {
        if (commandResult.blocks().stream().noneMatch(ReplyBlock.Navigation.class::isInstance))
            return commandResult;
        CommandRelatedActionProvider actionProvider = objectProvider.getIfAvailable();
        List<ReplyBlock> blocks = new ArrayList<>(commandResult.blocks().size());
        int existingButtons = commandResult.blocks().stream().filter(ReplyBlock.Markdown.class::isInstance)
            .map(ReplyBlock.Markdown.class::cast).mapToInt(block -> block.message().buttons().size()).sum();
        int available = Math.max(0, Math.min(limits.getMaxActions(), MAX_BUTTONS) - existingButtons);
        Map<String, ReplyAction> resolved = new LinkedHashMap<>();
        for (ReplyBlock block : commandResult.blocks()) {
            if (!(block instanceof ReplyBlock.Navigation navigation)) {
                blocks.add(block);
                continue;
            }
            if (actionProvider == null || !commandResult.successful() || resolved.size() >= available)
                continue;
            List<ReplyAction> actions;
            try {
                actions = actionProvider.actions(origin, runtimeCommand, navigation.commands());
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
            if (!resolvedNavigation.isEmpty())
                blocks.add(new ReplyBlock.Actions(resolvedNavigation));
        }
        if (blocks.isEmpty())
            return commandResult.withBlocks(List.of(new ReplyBlock.Text("暂无可用的导航")));
        if (blocks.stream().allMatch(ReplyBlock.Actions.class::isInstance)) {
            return commandResult.withBlocks(resolved.values().stream()
                .<ReplyBlock>map(action -> new ReplyBlock.Text(action.text())).toList());
        }
        return commandResult.withBlocks(blocks);
    }
}
