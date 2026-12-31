package com.nnm.bot.warframe.plugin.persistent.curated.watch;

import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandResultStatus;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeGroupWatchRuleDTO;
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
import com.nnm.bot.warframe.persistent.curated.pojo.vo.watch.WarframeSubscriptionUsageVO;
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeGroupWatchRuleService;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionCommandDTO;
import jakarta.annotation.Resource;

/** 取消 Warframe 事件订阅。 */
@BotPluginCommand(code = WarframeCommandCodes.UNSUBSCRIBE, matchType = MatchType.PREFIX, readOnly = false)
// bot_group_bot、bot_group 校验当前群和机器人绑定；bot_group_member 定位调用者；
// wf_group_watch_rule 查找并删除本人成员的匹配订阅规则。渠道实例身份由 Provider 在内存边界解析。
public final class UnsubscribePlugin extends BotPlugin<WarframeSubscriptionCommandDTO> {
    /**
     * 提供命令的使用说明回复块。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @return 命令的使用说明回复块
     */
    @Override
    public ReplyBlock.HtmlData<WarframeSubscriptionUsageVO> usage(CommandInvocation invocation) {
        String text = "发送「%1$s #编号」或「%1$s 主题 [条件]」，只能取消自己在本群的订阅。".formatted(invocation.matchedAlias());
        return new ReplyBlock.HtmlData<>(Common.USAGE,
            WarframeSubscriptionUsageVO.fromTopics("Warframe 取消订阅说明", invocation.matchedAlias(), text));
    }

    /**
     * 取得已匹配的命令参数，供业务命令解析。
     *
     * @param invocation 当前命令调用
     * @return 已规范化的命令参数
     */
    @Override
    public WarframeSubscriptionCommandDTO parse(CommandInvocation invocation) {
        return WarframeSubscriptionCommandDTO.parse(invocation.arguments(), true);
    }

    /** 无参也需要执行菜单逻辑，不能只发送静态说明。 */
    @Override
    public boolean handlesEmptyArguments() {
        return true;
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
    public CommandResult handle(CommandInvocation invocation, WarframeSubscriptionCommandDTO input) {
        WarframeSubscriptionSpecDTO parsed = input.spec();
        Optional<BotGroupCommandContext> group = botGroupCommandContextResolver.resolve(invocation.context());
        if (group.isEmpty()) {
            return CommandResult.rejected("取消订阅只能在已绑定逻辑群组的群聊中使用");
        }
        BotGroupMember member =
            botGroupMemberIdentityResolver.requireMember(group.get().group().getId(), invocation.context());
        long groupId = group.get().group().getId();
        CommandResultStatus status = CommandResultStatus.INTERACTION;
        String title = "我的订阅";
        String subject = "";
        if (input.ruleId() != null) {
            Optional<WarframeGroupWatchRuleDTO> cancelled =
                warframeGroupWatchRuleService.cancelById(groupId, member.getId(), input.ruleId());
            status = cancelled.isPresent() ? CommandResultStatus.SUCCESS : CommandResultStatus.REJECTED;
            subject = cancelled.map(WarframeSubscriptionUsageVO::ruleLabel).orElse("#" + input.ruleId());
        } else if (parsed != null) {
            status = warframeGroupWatchRuleService.cancel(groupId, member.getId(), parsed) ? CommandResultStatus.SUCCESS
                : CommandResultStatus.REJECTED;
            subject = WarframeSubscriptionUsageVO.describe(parsed);
        }
        if (status != CommandResultStatus.INTERACTION)
            title = status == CommandResultStatus.SUCCESS ? "订阅已取消" : "未找到该订阅";
        return SubscriptionMenu.current(status, Common.USAGE, title, subject,
            warframeGroupWatchRuleService.findEnabledRules(groupId, member.getId()), input.page(),
            invocation.matchedAlias());
    }
}
