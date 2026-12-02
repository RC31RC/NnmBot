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
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeGroupWatchRuleDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.watch.WarframeSubscriptionUsageVO;
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeGroupWatchRuleService;
import jakarta.annotation.Resource;

/** 创建 Warframe 事件订阅。 */
@BotPluginCommand(code = WarframeCommandCodes.SUBSCRIBE, matchType = MatchType.PREFIX)
// bot_group_bot、bot_group 校验当前群和机器人绑定；bot_group_member 解析或创建调用者；
// wf_group_watch_rule 保存订阅规则。渠道实例身份由 Provider 在内存边界解析。
public final class SubscribePlugin extends BotPlugin<Void, WarframeSubscriptionSpecDTO> {
    /**
     * 参数为空或不符合订阅语法时展示统一功能说明图片。
     *
     * @param invocation 当前命令调用
     * @return 当前参数不能形成订阅规格时为真
     */
    @Override
    public boolean shouldShowFunctionDescription(CommandInvocation invocation) {
        return super.shouldShowFunctionDescription(invocation)
            || WarframeSubscriptionSpecDTO.parse(invocation.arguments()) == null;
    }

    @Override
    protected String usageText(CommandInvocation invocation) {
        return "发送「%s 主题 [条件]」建立规则。多个筛选条件用空格分隔。".formatted(invocation.matchedAlias());
    }

    @Override
    protected WarframeSubscriptionUsageVO functionDescriptionData(CommandInvocation invocation) {
        return WarframeSubscriptionUsageVO.fromTopics("Warframe 订阅说明", invocation.matchedAlias(),
            usageText(invocation));
    }

    /**
     * 取得已匹配的命令参数，供业务命令解析。
     *
     * @param invocation 当前命令调用
     * @param prepared 无额外准备输入
     * @return 已规范化的命令参数
     */
    @Override
    protected WarframeSubscriptionSpecDTO parse(CommandInvocation invocation, Void prepared) {
        return WarframeSubscriptionSpecDTO.parse(invocation.arguments());
    }

    @Resource
    private BotGroupCommandContextResolver groupResolver;
    @Resource
    private BotGroupMemberIdentityResolver memberResolver;
    @Resource
    private WarframeGroupWatchRuleService ruleService;

    /**
     * 根据命令参数调用业务服务并组装命令结果。
     *
     * @param invocation 命令执行上下文，包含用户、作用域和已匹配参数。
     * @param prepared 普通命令无需前置输入，固定为 null。
     * @return 命令处理结果，包含文本、展示对象或明确的输入错误。
     */
    @Override
    public CommandResult handle(CommandInvocation invocation, Void prepared, WarframeSubscriptionSpecDTO parsed) {
        if (parsed == null) {
            return CommandResult.rejected(usageText(invocation));
        }
        Optional<BotGroupCommandContext> group = groupResolver.resolve(invocation.context());
        if (group.isEmpty()) {
            return CommandResult.rejected("订阅只能在已绑定逻辑群组的群聊中使用");
        }
        BotGroupMember member = memberResolver.requireMember(group.get().group().getId(), invocation.context());
        WarframeGroupWatchRuleDTO rule = ruleService.create(group.get().group().getId(), member.getId(), parsed.type(),
            parsed.key(), parsed.value());
        return CommandResult
            .text("订阅成功：" + rule.getWatchType() + " / " + rule.getWatchKey() + " / " + rule.getWatchValue());
    }

}
