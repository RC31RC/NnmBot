package com.nnm.bot.warframe.plugin.persistent.curated.watch;

import com.nnm.bot.core.messaging.CommandTriggerLookup;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandResultStatus;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionCreationDTO;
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
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionCommandDTO;
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeSubscriptionNodeService;
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeSubscriptionValidationService;
import com.nnm.bot.warframe.runtime.service.vendor.WarframeVendorRotationService;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.WarframeWeaponVendorVO.WeaponVO;
import com.nnm.bot.warframe.persistent.curated.config.watch.WarframeSubscriptionProperties;
import jakarta.annotation.Resource;
import java.util.List;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic;
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeWorldStateWatchService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeWorldStateService;

/** 创建 Warframe 事件订阅。 */
@BotPluginCommand(code = WarframeCommandCodes.SUBSCRIBE, matchType = MatchType.PREFIX, readOnly = false)
public final class SubscribePlugin extends BotPlugin<WarframeSubscriptionCommandDTO> {
    /** 从已发布的命令配置读取关联入口。 */
    @Resource
    private CommandTriggerLookup commandTriggerLookup;

    /**
     * 提供命令的使用说明回复块。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @return 命令的使用说明回复块
     */
    @Override
    public ReplyBlock.HtmlData<WarframeSubscriptionUsageVO> usage(CommandInvocation invocation) {
        String text = "每条订阅须满足全部条件。不同目标请分别订阅，取消方式见回执。";
        return new ReplyBlock.HtmlData<>(Common.USAGE,
            WarframeSubscriptionUsageVO.fromTopics("订阅指南", invocation.matchedAlias(), text));
    }

    /**
     * 取得已匹配的命令参数，供业务命令解析。
     *
     * @param invocation 当前命令调用
     * @return 已规范化的命令参数
     */
    @Override
    public WarframeSubscriptionCommandDTO parse(CommandInvocation invocation) {
        return WarframeSubscriptionCommandDTO.parse(invocation.arguments(), false);
    }

    /** 无参也需要执行菜单逻辑，不能只发送静态说明。 */
    @Override
    public boolean handlesEmptyArguments() {
        return true;
    }

    /** 与写入校验共用地区候选目录。 */
    @Resource
    private WarframeSubscriptionValidationService warframeSubscriptionValidationService;

    /** 读取最新世界状态供赏金菜单使用。 */
    @Resource
    private WarframeWorldStateService warframeWorldStateService;
    /** 与提醒共用赏金条件。 */
    @Resource
    private WarframeWorldStateWatchService warframeWorldStateWatchService;
    /** 读取商人武器目录，不要求当轮已有加成。 */
    @Resource
    private WarframeVendorRotationService warframeVendorRotationService;
    /** 菜单沿用特殊入侵奖励配置。 */
    @Resource
    private WarframeSubscriptionProperties warframeSubscriptionProperties;
    /** 按任务读取可选择的星图节点。 */
    @Resource
    private WarframeSubscriptionNodeService warframeSubscriptionNodeService;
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
        if (parsed == null) {
            WarframeSubscriptionTopic topic =
                !input.path().isEmpty() ? WarframeSubscriptionTopic.find(input.path().getFirst()) : null;
            if (topic == WarframeSubscriptionTopic.CETUS_NIGHT)
                topic = WarframeSubscriptionTopic.OSTRONS;
            if (topic != null && topic.isBounty() && topic != WarframeSubscriptionTopic.HEX_CACHES)
                return SubscriptionMenu.bounties(invocation.matchedAlias(), input, topic,
                    warframeWorldStateWatchService.bountyFilters(warframeWorldStateService.getCurrentState(), topic),
                    warframeSubscriptionNodeService.bountyNodes(topic),
                    warframeSubscriptionValidationService.bountyTitles(topic));
            if (topic == WarframeSubscriptionTopic.INVASIONS)
                return SubscriptionMenu.invasions(invocation.matchedAlias(), input,
                    warframeSubscriptionProperties.getSpecialInvasionRewards());
            if (!input.path().isEmpty()) {
                WarframeSubscriptionTopic selected = WarframeSubscriptionTopic.find(input.path().getFirst());
                if (selected != null && selected.getDefaultBonus() != null) {
                    List<String> weapons = input.path().size() == 2 ? warframeVendorRotationService.weapons().vendors()
                        .stream().filter(vendor -> selected.getType().equals(vendor.code()))
                        .flatMap(vendor -> vendor.weapons().stream()).map(WeaponVO::name)
                        .filter(name -> name != null && !name.isBlank()).distinct().toList() : List.of();
                    return SubscriptionMenu.weapons(invocation.matchedAlias(), input, selected, weapons);
                }
            }
            return SubscriptionMenu.choose(invocation.matchedAlias(), input, warframeSubscriptionNodeService,
                usage(invocation));
        }
        Optional<BotGroupCommandContext> group = botGroupCommandContextResolver.resolve(invocation.context());
        if (group.isEmpty()) {
            return CommandResult.rejected("订阅只能在已绑定逻辑群组的群聊中使用");
        }
        BotGroupMember member =
            botGroupMemberIdentityResolver.requireMember(group.get().group().getId(), invocation.context());
        long groupId = group.get().group().getId();
        WarframeSubscriptionCreationDTO creation =
            warframeGroupWatchRuleService.create(groupId, member.getId(), parsed.type(), parsed.key(), parsed.value());
        WarframeGroupWatchRuleDTO rule = creation.rule();
        CommandResultStatus status = creation.created() ? CommandResultStatus.SUCCESS : CommandResultStatus.INTERACTION;
        String title = creation.created() ? "已订阅" : "已存在相同订阅";
        return SubscriptionMenu.current(status, Common.USAGE, rule.isNotifyEnabled() ? title : "通知已暂停",
            WarframeSubscriptionUsageVO.ruleLabel(rule),
            warframeGroupWatchRuleService.findEnabledRules(groupId, member.getId()), 1,
            commandTriggerLookup.find(WarframeCommandCodes.UNSUBSCRIBE).orElse(""));
    }
}
