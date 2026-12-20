package com.nnm.bot.warframe.plugin.persistent.curated.watch;

import com.nnm.bot.warframe.persistent.curated.pojo.vo.watch.WarframeSubscriptionUsageVO;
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
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeGroupWatchRuleService;
import jakarta.annotation.Resource;
import java.util.List;

/** 查看当前群成员自己的 Warframe 蹲任务规则。 */
@BotPluginCommand(code = WarframeCommandCodes.WATCH_LIST, matchType = MatchType.EXACT)
// 只读取当前群组成员自己的 wf_group_watch_rule，不暴露同群其他成员的规则。
public final class WatchListPlugin extends BotPlugin<Void> {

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
    public CommandResult handle(CommandInvocation invocation, Void parsed) {
        Optional<BotGroupCommandContext> group = botGroupCommandContextResolver.resolve(invocation.context());
        if (group.isEmpty()) {
            return CommandResult.rejected("蹲任务只能在已绑定逻辑群组的群聊中使用");
        }
        BotGroupMember member =
            botGroupMemberIdentityResolver.requireMember(group.get().group().getId(), invocation.context());
        List<WarframeGroupWatchRuleDTO> rules =
            warframeGroupWatchRuleService.findEnabledRules(group.get().group().getId(), member.getId());
        List<RuleVO> entries = rules.stream().map(rule -> new RuleVO(WarframeSubscriptionUsageVO.ruleLabel(rule),
            rule.isNotifyEnabled() ? "提醒已开启" : "通知已暂停", "取消订阅 #" + rule.getId())).toList();
        StringBuilder text = new StringBuilder(entries.isEmpty() ? "当前没有启用的蹲任务" : "当前蹲任务");
        entries.forEach(rule -> text.append("\n- ").append(rule.type()).append(" / ").append(rule.key()).append(" / ")
            .append(rule.value()));
        return CommandResult.htmlWithFallback(new WatchListVO(entries), text.toString());
    }

    /** 当前成员的启用订阅，空列表也可以渲染。 */
    public record WatchListVO(List<RuleVO> rules) {
    }

    /** 每条规则在卡片中占一行。 */
    public record RuleVO(String type, String key, String value) {
    }
}
