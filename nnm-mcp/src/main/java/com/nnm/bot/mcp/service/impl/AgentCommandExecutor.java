package com.nnm.bot.mcp.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.service.BotGroupCommandContextResolver;
import com.nnm.bot.core.group.service.BotGroupMemberIdentityResolver;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandAccessDecision;
import com.nnm.bot.core.plugin.api.CommandAccessPolicy;
import com.nnm.bot.core.plugin.api.CommandCostConfigurationDTO;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyAction;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.execution.CommandCall;
import com.nnm.bot.core.plugin.execution.CommandDispatcher;
import com.nnm.bot.core.plugin.execution.CommandMatch;
import com.nnm.bot.core.plugin.execution.CommandRejectedException;
import com.nnm.bot.core.plugin.execution.GroupCommandCoordinator;
import com.nnm.bot.core.plugin.registry.CommandRegistry;
import com.nnm.bot.core.plugin.registry.RuntimeCommand;
import com.nnm.bot.core.resource.ResourceScope;
import com.nnm.bot.warframe.constant.WarframeManagementErrorCode;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.watch.WarframeSubscriptionUsageVO;
import com.nnm.bot.warframe.plugin.runtime.market.WarframePriceTrendChart.ChartedVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO;
import jakarta.annotation.Resource;
import java.util.Objects;
import org.springframework.core.ResolvableType;
import org.springframework.stereotype.Component;

/** 将受信任的消息身份和已校验的参数交给原命令链，不保留原生消息和附件。 */
@Component
final class AgentCommandExecutor {
    /** 仅按稳定命令码取得已注册插件。 */
    @Resource
    private CommandRegistry commandRegistry;
    /** 工具目录和提案只预检权限，不认领消息、不触发冷却和积分。 */
    @Resource
    private CommandAccessPolicy commandAccessPolicy;
    /** 复用命令权限与积分事务。 */
    @Resource
    private CommandDispatcher commandDispatcher;
    /** 从平台身份恢复已启用的群绑定。 */
    @Resource
    private BotGroupCommandContextResolver botGroupCommandContextResolver;
    /** 从最新绑定重建子命令上下文。 */
    @Resource
    private GroupCommandCoordinator groupCommandCoordinator;
    /** 每次调用重新核对成员身份。 */
    @Resource
    private BotGroupMemberIdentityResolver botGroupMemberIdentityResolver;
    /** 插件输出转换为独立 JSON，不持有资源。 */
    @Resource
    private ObjectMapper objectMapper;

    /** 群与发言人必须明确。成员和可委托的 QQ 号允许为空，避免给公开命令增加账号门槛。 */
    record Actor(BotMessageContext source, long group, Long member, String qq) {
        /** 用于隔离待确认写操作。 */
        boolean owns(Actor other) {
            return group == other.group && Objects.equals(member, other.member) && Objects.equals(qq, other.qq)
                && source.conversationId().equals(other.source.conversationId())
                && source.platform() == other.source.platform() && source.senderId().equals(other.source.senderId())
                && source.botAccountId().equals(other.source.botAccountId());
        }
    }

    /** 群绑定失效时拒绝建立会话。成员快照只用于防止换人、后台委托和维护授权。 */
    Actor actor(BotMessageContext context) {
        long group = botGroupCommandContextResolver.resolve(context).orElseThrow().group().getId();
        // 是否要求成员或积分账户由原命令决定。未绑定的官方 OpenID 仍可执行公开查询。
        BotGroupMember member = botGroupMemberIdentityResolver.findEligibleMember(group, context).orElse(null);
        if (member == null)
            return new Actor(context, group, null, null);
        return new Actor(context, group, member.getId(), BotGroupMemberIdentityResolver.verifiedQqId(context, member));
    }

    /** 工具不接受调用方提供的别名、账号或机器人实例。 */
    RuntimeCommand command(String code) {
        return commandRegistry.command(code).orElseThrow();
    }

    /** 只为目录和待确认提案预检原命令策略。实际执行与结算由公共管线独立复核。 */
    CommandAccessDecision checkAccess(Actor actor, RuntimeCommand command) {
        BotMessageContext source = actor.source();
        BotMessageContext context = source.forMcpCommand(source.messageId(), command.descriptor().code());
        return commandAccessPolicy.check(context, command.descriptor(), command.configuration());
    }

    /** 读取命令标价用于提案展示与自动调用上限，不查询余额或记账。 */
    long configuredCostPoints(RuntimeCommand command) {
        CommandCostConfigurationDTO cost = command.configuration().policy().cost();
        return cost.chargeable() ? cost.costPoints() : 0;
    }

    /** 用独立事件 ID 执行并在资源关闭前复制允许的字段。后台不继承群管理角色。 */
    ObjectNode execute(Actor actor, RuntimeCommand command, Object parameters, String eventId) {
        BotMessageContext source = actor.source();
        String code = command.descriptor().code();
        BotMessageContext context = source.forMcpCommand(eventId, code);
        // query 只填入已选定插件的参数槽，不再匹配命令，也不接收模型提供的附件或群身份。
        String arguments = parameters instanceof String query ? query : "";
        CommandInvocation invocation = new CommandInvocation(context, code, command.descriptor().name(), arguments);
        CommandMatch match = groupCommandCoordinator.prepare(new CommandMatch(command, invocation)).orElseThrow();
        if (!actor.owns(actor(match.invocation().context())))
            return error("群绑定或成员身份已变更");
        try (ResourceScope resources = new ResourceScope()) {
            CommandCall<?> call = parameters instanceof String ? CommandCall.text(match)
                : structured(match, command.plugin(), parameters);
            CommandResult result = commandDispatcher.executeTool(call, resources);
            if (result == null)
                return error("该命令没有返回匹配结果");
            ObjectNode output = objectMapper.createObjectNode().put("status", result.status().name());
            ArrayNode blocks = output.putArray("blocks");
            for (ReplyBlock block : result.blocks()) {
                if (block instanceof ReplyBlock.Text text)
                    blocks.addObject().put("text", text.content());
                else if (block instanceof ReplyBlock.Markdown markdown)
                    blocks.addObject().put("text", markdown.plainTextContent());
                else if (block instanceof ReplyBlock.Actions actions && !blocks.isEmpty()) {
                    // 保持文章正文和链接同块。只暴露公开 HTTPS 地址，内部菜单和命令回调不交给模型。
                    ObjectNode article = (ObjectNode)blocks.get(blocks.size() - 1);
                    for (ReplyAction action : actions.items()) {
                        if (action instanceof ReplyAction.Link link && link.value().startsWith("https://"))
                            article.withArray("links").addObject().put("title", link.label()).put("href", link.value());
                    }
                } else if (block instanceof ReplyBlock.HtmlData<?> html) {
                    if (html.data() instanceof WarframeSubscriptionUsageVO subscription)
                        blocks.addObject().put("text", subscription.title());
                    else if (html.data() instanceof ChartedVO<?> charted)
                        // 两类行情曲线的图片是 Base64 展示资源。只序列化统计数据和可追问的原始时间点。
                        blocks.addObject().set("data", objectMapper.valueToTree(charted.data()));
                    else if (html.data() instanceof WarframeWorldStateVO world) {
                        // visualItems 与 items 同源，前者包含渲染图层，不进入会话回执。
                        ObjectNode data = blocks.addObject().putObject("data");
                        data.set("items", objectMapper.valueToTree(world.items()));
                        if (world.notice() != null && !world.notice().isBlank())
                            data.put("notice", world.notice());
                    } else
                        blocks.addObject().set("data", objectMapper.valueToTree(html.data()));
                }
            }
            return output;
        } catch (CommandRejectedException rejected) {
            if (rejected.result() != null && !rejected.result().blocks().isEmpty()
                && rejected.result().blocks().getFirst() instanceof ReplyBlock.Text text)
                return error(text.content());
            return error("命令未完成，请检查条件和积分");
        } catch (BusinessException denied) {
            // 明确未命中按拒绝退还单轮预算。只有这个业务原因允许继续检索，不靠匹配中文文案判断。
            ObjectNode rejection = error(denied.getMessage());
            if (denied.getCode() == WarframeManagementErrorCode.ENTITY_NAME_NOT_MATCHED.getCode())
                rejection.put("reason", WarframeManagementErrorCode.ENTITY_NAME_NOT_MATCHED.name());
            return rejection;
        }
    }

    /** 验证运行时注册的泛型，避免配置变化导致参数交给错误插件。 */
    private static <A> CommandCall<A> structured(CommandMatch match, BotPlugin<A> plugin, Object parameters) {
        Class<?> type = ResolvableType.forClass(plugin.getClass()).as(BotPlugin.class).getGeneric().resolve();
        if (type == null || (parameters == null ? type != Void.class : !type.isInstance(parameters)))
            throw new IllegalArgumentException("插件参数类型不匹配");
        @SuppressWarnings("unchecked")
        A input = (A)parameters;
        return CommandCall.structured(match, plugin, input);
    }

    /** 对模型仅给出可公开的失败信息。 */
    ObjectNode error(String message) {
        return objectMapper.createObjectNode().put("status", "REJECTED").put("message", message);
    }
}
