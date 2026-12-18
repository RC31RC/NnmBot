package com.nnm.bot.warframe.plugin.persistent.curated.watch;

import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionSpecDTO;

import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.service.BotGroupCommandContext;
import java.util.Optional;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.core.group.service.BotGroupCommandContextResolver;
import com.nnm.bot.core.group.service.BotGroupMemberIdentityResolver;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene.Common;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeGroupWatchRuleDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.watch.WarframeSubscriptionUsageVO;
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeGroupWatchRuleService;
import jakarta.annotation.Resource;

/** 创建 Warframe 事件订阅。 */
@BotPluginCommand(code = WarframeCommandCodes.SUBSCRIBE, matchType = MatchType.PREFIX, readOnly = false)
// bot_group_bot、bot_group 校验当前群和机器人绑定；bot_group_member 解析或创建调用者；
// wf_group_watch_rule 保存订阅规则。渠道实例身份由 Provider 在内存边界解析。
public final class SubscribePlugin extends BotPlugin<WarframeSubscriptionSpecDTO> {
    /**
     * 提供命令的使用说明回复块。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @return 命令的使用说明回复块
     */
    @Override
    public ReplyBlock.HtmlData<WarframeSubscriptionUsageVO> usage(CommandInvocation invocation) {
        String text = "发送「%s 主题 [条件]」建立规则，主题可放在条件前后。多个备选条件可用竖线分隔。".formatted(invocation.matchedAlias());
        return new ReplyBlock.HtmlData<>(Common.USAGE,
            WarframeSubscriptionUsageVO.fromTopics("Warframe 订阅说明", invocation.matchedAlias(), text));
    }

    /**
     * 取得已匹配的命令参数，供业务命令解析。
     *
     * @param invocation 当前命令调用
     * @return 已规范化的命令参数
     */
    @Override
    public WarframeSubscriptionSpecDTO parse(CommandInvocation invocation) {
        return WarframeSubscriptionSpecDTO.parse(invocation.arguments());
    }

    @Resource
    private BotGroupCommandContextResolver botGroupCommandContextResolver;
    @Resource
    private BotGroupMemberIdentityResolver botGroupMemberIdentityResolver;
    @Resource
    private WarframeGroupWatchRuleService warframeGroupWatchRuleService;

    /**
     * 根据命令参数调用业务服务并组装命令结果。
     *
     * @param invocation 命令执行上下文，包含用户、作用域和已匹配参数。
     * @return 命令处理结果，包含文本、展示对象或明确的输入错误。
     */
    @Override
    public CommandResult handle(CommandInvocation invocation, WarframeSubscriptionSpecDTO parsed) {
        if (parsed == null) {
            return CommandResult.rejected(usage(invocation));
        }
        Optional<BotGroupCommandContext> group = botGroupCommandContextResolver.resolve(invocation.context());
        if (group.isEmpty()) {
            return CommandResult.rejected("订阅只能在已绑定逻辑群组的群聊中使用");
        }
        BotGroupMember member =
            botGroupMemberIdentityResolver.requireMember(group.get().group().getId(), invocation.context());
        WarframeGroupWatchRuleDTO rule = warframeGroupWatchRuleService.create(group.get().group().getId(),
            member.getId(), parsed.type(), parsed.key(), parsed.value());
        return CommandResult
            .text("订阅成功：" + rule.getWatchType() + " / " + rule.getWatchKey() + " / " + rule.getWatchValue());
    }

}
