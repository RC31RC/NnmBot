package com.nnm.bot.warframe.plugin;

import com.nnm.bot.core.messaging.constant.BotMessageConstants.CommandDisplay;
import com.nnm.bot.core.messaging.constant.BotMessageConstants;
import com.nnm.bot.core.messaging.model.RelatedCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandPage;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.warframe.constant.WarframeCommandInputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** 物品查询共用的候选导航。原命令负责保留筛选条件，回复层决定按钮或文字。 */
public final class WarframeCommandChoices {
    /** 无状态工具。 */
    private WarframeCommandChoices() {}

    /**
     * 同分候选仅返回选择入口，不执行后续业务。展示本地名称，按钮携带明确的查询参数和原筛选， 无需保存用户会话或在点击时按可能已变化的候选序号选品。 候选翻页复用注册表的「第N页」后缀，保留独立的结果页码。
     */
    public static <T> CommandResult select(CommandInvocation invocation, List<T> candidates,
        Function<T, String> displayName, Function<T, String> query) {
        int rows = BotMessageConstants.MAX_KEYBOARD_ROWS;
        CommandPage page = candidates.size() <= rows ? new CommandPage(1, 1, 0, candidates.size())
            : CommandPage.select(invocation, candidates.size(), rows - 1);
        List<RelatedCommand> choices = new ArrayList<>();
        for (T candidate : candidates.subList(page.start(), page.end())) {
            String arguments = query.apply(candidate);
            if (arguments.length() <= WarframeCommandInputConstants.MAX_QUERY_LENGTH)
                RelatedCommand
                    .query(invocation.commandCode(), displayName.apply(candidate), CommandDisplay.REQUIRED, arguments)
                    .ifPresent(choices::add);
        }
        if (choices.isEmpty())
            return CommandResult.rejected("匹配到多个结果，请缩短筛选条件或使用完整名称。");
        String message = page.total() == 1 ? "匹配到多个结果，请选择要查询的物品。"
            : "匹配到 %d 项，请选择要查询的物品（第 %d/%d 页）。".formatted(candidates.size(), page.number(), page.total());
        List<ReplyBlock> blocks = new ArrayList<>();
        blocks.add(new ReplyBlock.Text(message));
        blocks.add(BotPlugin.navigation(1, choices));
        if (page.total() > 1)
            blocks.add(BotPlugin.navigation(2,
                CommandPage.navigation(invocation.commandCode(), invocation.arguments(), page.number(), page.total())));
        return CommandResult.interaction(blocks);
    }
}
