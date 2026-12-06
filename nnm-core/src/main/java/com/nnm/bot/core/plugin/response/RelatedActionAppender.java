package com.nnm.bot.core.plugin.response;

import cn.hutool.core.collection.CollUtil;
import com.nnm.bot.core.config.ReplyProperties;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.messaging.model.BotMarkdownMessage;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.api.ReplyAction;
import com.nnm.bot.core.plugin.registry.RuntimeCommand;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** 将导航块就地转换为供回复规划使用的 Markdown；可选导航失败时保留业务内容。 */
@Slf4j
@Component
public class RelatedActionAppender {
    private static final int BUTTONS_PER_ROW = 5;
    private static final int MAX_BUTTONS = 25;
    @Resource
    private ObjectProvider<CommandRelatedActionProvider> objectProvider;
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
     * 解析命令结果。
     *
     * @param origin 源站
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
        int available = Math.max(0, limits.getMaxActions() - existingButtons);
        for (ReplyBlock block : commandResult.blocks()) {
            if (!(block instanceof ReplyBlock.Navigation navigation)) {
                blocks.add(block);
                continue;
            }
            if (actionProvider == null || !commandResult.successful() || available == 0)
                continue;
            List<ReplyAction> actions;
            try {
                actions = actionProvider.actions(origin, runtimeCommand, navigation.commands());
            } catch (RuntimeException exception) {
                // 可选导航无法解析时继续发送原业务内容。
                log.warn("关联命令解析失败 command={}", runtimeCommand.descriptor().code(), exception);
                continue;
            }
            List<BotMarkdownMessage.Button> buttons = new ArrayList<>();
            for (ReplyAction action : CollUtil.emptyIfNull(actions)) {
                if (buttons.size() == available || buttons.size() == MAX_BUTTONS)
                    break;
                if (buttons.stream().noneMatch(button -> button.value().equals(action.value())))
                    buttons.add(new BotMarkdownMessage.Button(action.label(), action.value(),
                        action instanceof ReplyAction.Link, buttons.size() / BUTTONS_PER_ROW));
            }
            if (!buttons.isEmpty()) {
                blocks.add(new ReplyBlock.Markdown(BotMarkdownMessage.content("相关查询").withButtons(buttons), null));
                available -= buttons.size();
            }
        }
        return blocks.isEmpty() ? CommandResult.text("暂无可用的导航") : commandResult.withBlocks(blocks);
    }
}
