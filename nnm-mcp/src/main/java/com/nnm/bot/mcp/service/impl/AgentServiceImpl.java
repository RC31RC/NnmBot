package com.nnm.bot.mcp.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.nnm.bot.admin.service.auth.RbacAccountService;
import com.nnm.bot.admin.service.system.UserProfileService;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.SenderGroupRole;
import com.nnm.bot.core.messaging.constant.BotMessageScope;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.plugin.api.CommandAccessDecision;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandPolicyDTO;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandResultStatus;
import com.nnm.bot.core.plugin.registry.RuntimeCommand;
import com.nnm.bot.mcp.config.AgentProperties;
import com.nnm.bot.mcp.constant.AgentTool;
import com.nnm.bot.mcp.mapper.AgentCommandResultMapper;
import com.nnm.bot.mcp.pojo.dto.AgentSessionDTO;
import com.nnm.bot.mcp.pojo.vo.AgentTicketVO;
import com.nnm.bot.mcp.service.AgentService;
import com.nnm.bot.mcp.service.impl.AgentCommandExecutor.Actor;
import com.nnm.bot.warframe.constant.WarframePermissions;
import com.nnm.bot.warframe.constant.WarframeCatalogSection;
import com.nnm.bot.warframe.constant.WarframeWikiSection;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketScreenshotDTO;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketBatchPriceQuery;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionCommandDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.query.reference.WarframeWikiQuery;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.watch.WarframeSubscriptionUsageVO;
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeSubscriptionValidationService;
import com.nnm.bot.warframe.persistent.official.pojo.query.reference.WarframeCatalogQuery;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.OrderFilter;
import com.nnm.bot.warframe.runtime.constant.WikiRefreshStatus;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketCommandDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenReviewBasisDTO.FamilyDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenReviewBasisDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenReviewDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.DescendiaRefreshDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.AcrithisVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.NatahgasaCardVO;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenReviewService;
import com.nnm.bot.warframe.runtime.service.vendor.WarframeVendorRotationService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeDescendiaService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeRotationEntryService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.cache2k.Cache2kBuilder;
import org.cache2k.Cache;
import org.springframework.stereotype.Service;

/** 在授权轮次内执行只读命令、检查已发布快照或申请写入。订阅与奖励补录须由本人另发确认。 */
@Slf4j
@Service
public class AgentServiceImpl implements AgentService {
    private static final Set<String> MARKET_FIELDS = Set.of("itemInput", "platform", "filter", "maxLevel", "page");
    private static final String REVIEW = "riven-review";
    /** 核验需要跨多次公开检索，令牌仍不能长于消息去重窗口。 */
    private static final Duration REVIEW_LIMIT = Duration.ofMinutes(10);
    private static final String CONNECT = "连接后台";
    private static final String DISCONNECT = "断开后台";
    private static final String CONFIRM = "确认 ";

    /** 与写入端共用订阅目录校验。取消旧订阅不依赖目录仍有该条目。 */
    @Resource
    private WarframeSubscriptionValidationService warframeSubscriptionValidationService;

    /** 仅专用群轮次读取市场原榜，写入仍由命令执行器派发。 */
    @Resource
    private WarframeRivenReviewService warframeRivenReviewService;
    /** 与后台相同的账户、启用状态和权限来源。 */
    @Resource
    private RbacAccountService rbacAccountService;
    /** 商人轮换与人工结果仍由后台同一服务验证。 */
    @Resource
    private WarframeVendorRotationService warframeVendorRotationService;
    /** 沉沦之地只接受当前有效楼层和候选。 */
    @Resource
    private WarframeDescendiaService warframeDescendiaService;

    /** 仅查待确认的命令码。本人、申请内容与有效期由普通命令复核。 */
    @Resource
    private WarframeRotationEntryService warframeRotationEntryService;

    /** 本机 MCP 凭据及时限。 */
    @Resource
    private AgentProperties agentProperties;
    /** 执行经校验的结构化调用。 */
    @Resource
    private AgentCommandExecutor agentCommandExecutor;
    /** 后台账户唯一的 QQ 号。 */
    @Resource
    private UserProfileService userProfileService;
    /** 本机工具结果编码。 */
    @Resource
    private ObjectMapper objectMapper;

    private Cache<String, AgentTurn> turns;
    private Cache<String, Boolean> receipts;
    private Cache<String, Actor> delegations;
    private Cache<UUID, Actor> tickets;
    private Cache<String, SubscriptionProposal> proposals;

    /** 原订阅命令参数和申请时费用。 */
    private record SubscriptionProposal(Actor owner, String code, WarframeSubscriptionCommandDTO input, long cost,
        String eventId) {
    }

    /** 不依赖客户端正常退出清理，工具回执与原消息去重窗口分别计时。 */
    @PostConstruct
    void initialize() {
        int capacity = agentProperties.getCapacity();
        turns = new Cache2kBuilder<String, AgentTurn>() {}.entryCapacity(capacity).expireAfterWrite(REVIEW_LIMIT)
            .expiryPolicy((key, turn, start, previous) -> turn.deadline.toEpochMilli()).sharpExpiry(true).build();
        receipts = new Cache2kBuilder<String, Boolean>() {}.entryCapacity(capacity)
            .expireAfterWrite(agentProperties.getReceiptTtl()).sharpExpiry(true).build();
        tickets = new Cache2kBuilder<UUID, Actor>() {}.entryCapacity(capacity)
            .expireAfterWrite(agentProperties.getTicketTtl()).sharpExpiry(true).build();
        delegations = new Cache2kBuilder<String, Actor>() {}.entryCapacity(capacity)
            .expireAfterWrite(agentProperties.getDelegationTtl()).sharpExpiry(true).build();
        proposals = new Cache2kBuilder<String, SubscriptionProposal>() {}.entryCapacity(capacity)
            .expireAfterWrite(agentProperties.getConfirmationTtl()).sharpExpiry(true).build();
    }

    /** 关闭实例的临时授权。 */
    @PreDestroy
    void close() {
        turns.close();
        receipts.close();
        tickets.close();
        delegations.close();
        proposals.close();
    }

    /** 只签发一次性票据，浏览器不持有 MCP 凭据。 */
    @Override
    public AgentTicketVO issueTicket(long userId) {
        if (agentProperties.getSecret().isBlank())
            return new AgentTicketVO(null, "尚未开启 MCP 授权");
        String qq = userProfileService.profile(userId).qqNumber();
        Actor actor = qq == null ? null : delegations.peek(qq);
        if (actor == null)
            return new AgentTicketVO(null, "请先设置后台 QQ 号，再用同一账号在目标群发送「nnm 连接后台」。");
        UUID ticket = UUID.randomUUID();
        tickets.put(ticket, actor);
        return new AgentTicketVO(ticket, null);
    }

    /** 可信客户端持有共享密钥。群聊使用平台事件，网页只能兑换由后台签发的票据。 */
    @Override
    public JsonNode openSession(AgentSessionDTO session) {
        if (agentProperties.getSecret().isBlank())
            return agentCommandExecutor.error("MCP 尚未启用");
        try {
            Actor actor;
            String requestKey;
            boolean continuation = session.control() != null && session.control().startsWith(REVIEW + " ");
            boolean reviewing = continuation || REVIEW.equals(session.control());
            AgentTurn previous = null;
            if (session.ticket() != null) {
                if (session.platform() != null || session.senderId() != null || session.conversationId() != null
                    || session.botAccountId() != null || session.messageId() != null || session.groupRole() != null
                    || CONNECT.equals(session.control()) || reviewing)
                    return agentCommandExecutor.error("后台不能指定群身份");
                // 两次网页提问可能沿用同一次群授权，必须以本次票据区分，不能借用连接后台那条消息的编号。
                requestKey = "web:" + session.ticket();
                actor = tickets.peekAndRemove(session.ticket());
                if (actor == null || !actor.equals(delegations.peek(actor.qq()))
                    || !actor.owns(agentCommandExecutor.actor(actor.source())))
                    return agentCommandExecutor.error("后台票据已失效，请重新授权");
            } else {
                if (session.platform() == null || session.senderId() == null || session.conversationId() == null
                    || session.botAccountId() == null || session.messageId() == null || session.messageId().isBlank())
                    return agentCommandExecutor.error("群消息身份不完整");
                BotMessageContext context =
                    BotMessageContext.of(session.platform(), BotMessageScope.GROUP, session.botAccountId(),
                        session.senderId(), session.conversationId(), session.messageId(), "", "", null);
                // 已认证的接入端只转交当前事件的角色。群和成员由 Java 解析，确认操作另开会话重新校验。
                SenderGroupRole groupRole = SenderGroupRole.fromProtocol(session.groupRole());
                actor = agentCommandExecutor.actor(context.withGroupSender(groupRole, null));
                requestKey = String.join(":", session.platform().name(), session.botAccountId(),
                    session.conversationId(), session.senderId(), session.messageId());
                if (continuation) {
                    // 不伪造新群消息。接续必须持有上一批的令牌，仍属原成员、原事件和原群角色。
                    String token = session.control().substring(REVIEW.length() + 1);
                    previous = turns.peek(token);
                    if (previous == null || !previous.requestKey.equals(requestKey) || !previous.actor.owns(actor)
                        || previous.actor.source().senderGroupRole() != actor.source().senderGroupRole()
                        || !previous.retireReview() || turns.peekAndRemove(token) != previous)
                        return agentCommandExecutor.error("核验批次已过期或身份已变化");
                } else if (!receipts.putIfAbsent(requestKey, true))
                    return objectMapper.createObjectNode().put("status", "DUPLICATE");
            }
            if (reviewing) {
                if (agentProperties.getMaxCalls() < 2)
                    return agentCommandExecutor.error("每轮至少需要一次融合查询和一次上传额度");
                for (AgentTool tool : List.of(AgentTool.RIVEN_SPLICE, AgentTool.RIVEN_MARKET_UPLOAD)) {
                    RuntimeCommand command = agentCommandExecutor.command(tool.getCode());
                    if (!tool.enabled(agentProperties.getTools()) || !command.configuration().enabled()
                        || command.readOnly() != tool.publicQuery()
                        || !agentCommandExecutor.checkAccess(actor, command).allowed())
                        return agentCommandExecutor.error("未获紫卡融合与市场词条上传权限");
                }
            }
            if (!reviewing && session.control() != null)
                return control(actor, session.control(), requestKey);
            String token = UUID.randomUUID().toString();
            Duration timeout = reviewing
                ? Duration.ofSeconds(Math.min(REVIEW_LIMIT.toSeconds(), agentProperties.getReceiptTtl().toSeconds()))
                : agentProperties.getTimeout();
            AgentTurn turn =
                new AgentTurn(actor, requestKey, Instant.now().plus(timeout), agentProperties.getMaxCalls(),
                    previous == null ? agentProperties.getMaxPoints() : previous.remainingQueryBudget);
            turn.reviewing = reviewing;
            ObjectNode grant = objectMapper.createObjectNode().put("token", token).put("maxCalls", turn.limit)
                .put("timeoutSeconds", timeout.toSeconds());
            if (previous != null) {
                turn.batchesLeft = previous.batchesLeft - 1;
            } else if (reviewing) {
                Map<String, FamilyDTO> catalog = warframeRivenReviewService.catalog();
                grant.set("families", objectMapper.valueToTree(catalog));
                // 最多每个家族一批。每批重新校验角色和开关，积分上限由整个任务共享。
                turn.batchesLeft = catalog.size() - 1;
            }
            turns.put(token, turn);
            return grant;
        } catch (BusinessException | NoSuchElementException denied) {
            return agentCommandExecutor.error("请检查群组绑定和成员权限");
        }
    }

    /** 仅处理客户端从用户原文中识别的保留操作，不允许模型发出确认。 */
    private ObjectNode control(Actor actor, String control, String requestKey) {
        ObjectNode answer = objectMapper.createObjectNode().put("status", "SUCCESS");
        if (CONNECT.equals(control) || DISCONNECT.equals(control)) {
            if (actor.qq() == null || actor.qq().isBlank())
                return agentCommandExecutor.error("请先完成 QQ 身份绑定");
            if (DISCONNECT.equals(control)) {
                delegations.remove(actor.qq());
                return answer.put("message", "已断开后台授权");
            }
            delegations.put(actor.qq(),
                new Actor(actor.source().withGroupSender(null, null), actor.group(), actor.member(), actor.qq()));
            return answer.put("message", "已授权本人 Art Bot 使用本群身份，按群命令计费，有效期 "
                + agentProperties.getDelegationTtl().toSeconds() + " 秒。发送「nnm 断开后台」撤销。");
        }
        if (!control.startsWith(CONFIRM))
            return agentCommandExecutor.error("无效操作");
        String key = control.substring(CONFIRM.length());
        SubscriptionProposal subscription = proposals.peek(key);
        if (subscription == null) {
            String code = warframeRotationEntryService.pendingCommand(key).orElse(null);
            if (!agentProperties.getTools().isMaintenance() || code == null)
                return agentCommandExecutor.error("确认码无效、已使用或不属于当前成员");
            RuntimeCommand command = agentCommandExecutor.command(code);
            // 确认使用本次消息的事件编号，不把确认码写入命令的幂等键。
            String eventId = "tool:" + UUID.nameUUIDFromBytes(requestKey.getBytes(StandardCharsets.UTF_8));
            return AgentCommandResultMapper
                .confirmation(agentCommandExecutor.execute(actor, command, control, eventId));
        }
        if (!actor.owns(subscription.owner()) || !proposals.removeIfEquals(key, subscription))
            return agentCommandExecutor.error("确认码无效、已使用或不属于当前成员");
        if (!agentProperties.getTools().isSubscription())
            return agentCommandExecutor.error("MCP 未开放订阅操作");
        RuntimeCommand command = agentCommandExecutor.command(subscription.code());
        if (agentCommandExecutor.configuredCostPoints(command) != subscription.cost())
            return agentCommandExecutor.error("积分费用已变化，请重新申请");
        // 使用确认消息的最新角色走命令事务，参数和子事件编号来自本人当时确认的申请。
        ObjectNode result = agentCommandExecutor.execute(actor, command, subscription.input(), subscription.eventId());
        return AgentCommandResultMapper.confirmation(result);
    }

    /** 关闭本轮临时令牌，保留原平台消息的去重记录。 */
    @Override
    public void closeSession(String token) {
        turns.remove(token);
    }

    /** 回调令牌在本机请求完成或超时后立即失效。 */
    @Override
    public boolean active(String token) {
        AgentTurn turn = turns.peek(token);
        return turn != null && Instant.now().isBefore(turn.deadline);
    }

    /** 目录按当前身份过滤。相同成员门槛仅检查一次，资料子工具共用 catalog 命令策略。 */
    @Override
    public List<Map<String, Object>> listTools(String token) {
        AgentTurn turn = turns.peek(token);
        if (turn == null || !Instant.now().isBefore(turn.deadline))
            throw new IllegalArgumentException("无效轮次");
        Actor actor = turn.actor;
        if (!isCurrentActor(actor))
            return List.of();
        List<Map<String, Object>> definitions = new ArrayList<>();
        Map<CommandPolicyDTO, Boolean> decisions = new HashMap<>();
        // 维护命令还有独立的后台权限，不能复用普通查询的授权结果。
        Map<CommandPolicyDTO, Boolean> entryDecisions = new HashMap<>();
        boolean maintenance = !turn.reviewing && agentProperties.getTools().isMaintenance() && canMaintainWorld(actor);
        for (AgentTool tool : AgentTool.values()) {
            if (!turn.permitsTool(tool) || !tool.enabled(agentProperties.getTools()))
                continue;
            if (tool.refresh()) {
                if (maintenance)
                    definitions.add(tool.definition(null, 0, ""));
                continue;
            }
            RuntimeCommand command;
            try {
                command = agentCommandExecutor.command(tool.getCode());
            } catch (NoSuchElementException missing) {
                continue;
            }
            if (!command.configuration().enabled() || !command.readOnly() && !tool.subscriptionChange()
                && !tool.rotationEntry() && tool != AgentTool.RIVEN_MARKET_UPLOAD)
                continue;
            Map<CommandPolicyDTO, Boolean> commandDecisions = tool.rotationEntry() ? entryDecisions : decisions;
            if (commandDecisions.computeIfAbsent(command.configuration().policy(),
                policy -> agentCommandExecutor.checkAccess(actor, command).allowed())) {
                long costPoints = agentCommandExecutor.configuredCostPoints(command);
                if (turn.reviewReferenceLookup(tool) && costPoints != 0)
                    continue;
                if (tool.publicQuery() && costPoints == 0)
                    turn.advertiseFreeQuery(tool);
                definitions.add(tool.definition(command, costPoints, commandUsage(actor, tool, command)));
            }
        }
        return definitions;
    }

    /** 只读取插件提供的展示示例，不派发命令。资料工具按实际命令触发词和分类提供示例。 */
    private String commandUsage(Actor actor, AgentTool tool, RuntimeCommand command) {
        String trigger = command.descriptor().preferredTrigger();
        if (trigger == null || trigger.isBlank())
            return "";
        // 订阅插件的用法是图片菜单，没有独立纯文本。参数示例由工具说明提供。
        if (tool == AgentTool.CATALOG)
            return String.join(" ",
                Arrays.stream(WarframeCatalogSection.values()).map(section -> section.example(trigger)).toList());
        if (tool.subscriptionChange())
            return "「" + trigger + " 主题 [条件]」";
        if (!tool.parsesQuery() && tool != AgentTool.MARKET && tool != AgentTool.WIKI)
            return trigger;
        CommandInvocation invocation = new CommandInvocation(actor.source(), tool.getCode(), trigger, "");
        String usage = command.plugin().resultUsage(invocation);
        return usage == null || usage.isBlank() ? trigger : usage;
    }

    /** 重放按调用身份返回同一结果，模型不能指定真正用于积分结算的事件 ID。 */
    @Override
    public JsonNode invoke(String token, String callId, String name, JsonNode arguments) {
        AgentTurn turn = turns.peek(token);
        if (turn == null)
            throw new IllegalArgumentException("无效轮次");
        AgentTool tool =
            Arrays.stream(AgentTool.values()).filter(item -> item.getCode().equals(name)).findFirst().orElse(null);
        if (tool == null || !turn.permitsTool(tool) || !arguments.isObject())
            return turn.once(callId, name, arguments, false, () -> agentCommandExecutor.error("工具或参数无效"));
        // 先校验再用不可变查询对象比较，省略默认页码和显式传入 1 共用回执。写入仍按完整原文比对。
        Object input;
        try {
            input = tool == AgentTool.RIVEN_MARKET_UPLOAD ? reviewInput(turn, arguments)
                : tool.refresh() || tool.subscriptionChange() ? arguments : queryInput(tool, arguments);
        } catch (IllegalArgumentException invalid) {
            return turn.once(callId, name, arguments, false, () -> agentCommandExecutor.error("工具参数不符合要求，请核对字段和数值范围"));
        }
        return turn.once(callId, name, input, tool.publicQuery(), () -> {
            try {
                if (!active(token))
                    return agentCommandExecutor.error("轮次已结束");
                // 工具名可以被客户端直接提交，不能仅依靠目录过滤。
                if (!turn.permitsTool(tool) || !tool.enabled(agentProperties.getTools()))
                    return agentCommandExecutor.error("MCP 未开放该工具");
                if (tool.refresh())
                    return refreshRotation(turn, tool, arguments);
                RuntimeCommand command = agentCommandExecutor.command(tool.getCode());
                if (tool.rotationEntry()) {
                    if ("本周候选".equals(input) && tool != AgentTool.PROPOSE_WEAPON) {
                        if (!command.configuration().enabled()
                            || !agentCommandExecutor.checkAccess(turn.actor, command).allowed())
                            return agentCommandExecutor.error("当前身份不可读取维护候选");
                        return rotationOptions(tool);
                    }
                    if (turn.proposed)
                        return agentCommandExecutor.error("每轮只能提交一个待确认操作");
                    ObjectNode preview = AgentCommandResultMapper.confirmation(
                        agentCommandExecutor.execute(turn.actor, command, input, commandEventId(turn, name, input)));
                    if (CommandResultStatus.SUCCESS.name().equals(preview.path("status").asText())) {
                        turn.proposed = true;
                        preview.put("status", "PENDING_CONFIRMATION");
                    }
                    return preview;
                }
                long cost = agentCommandExecutor.configuredCostPoints(command);
                // 直接提交工具名也要重新检查免费和授权条件，避免补查消耗上传预算。
                if (turn.reviewReferenceLookup(tool)
                    && (cost != 0 || !command.readOnly() || !command.configuration().enabled()
                        || !agentCommandExecutor.checkAccess(turn.actor, command).allowed()))
                    return agentCommandExecutor.error("本次核验不可补查资料");
                if (tool.subscriptionChange()) {
                    CommandAccessDecision decision = agentCommandExecutor.checkAccess(turn.actor, command);
                    if (!decision.allowed())
                        return agentCommandExecutor.error(decision.reason());
                    String condition = arguments.path("condition").asText("").strip();
                    if (arguments.size() != 1 || !arguments.path("condition").isTextual() || condition.isBlank()
                        || condition.length() > 100 || condition.chars().anyMatch(Character::isISOControl)
                        || turn.proposed)
                        return agentCommandExecutor.error("每轮只能申请一项，需明确主题和条件");
                    WarframeSubscriptionCommandDTO subscriptionInput =
                        WarframeSubscriptionCommandDTO.parse(condition, tool == AgentTool.CANCEL);
                    if (subscriptionInput.spec() == null)
                        return agentCommandExecutor.error("请指定完整订阅条件");
                    if (tool == AgentTool.SUBSCRIBE)
                        warframeSubscriptionValidationService.validate(subscriptionInput.spec());
                    // 显示解析后的实际逻辑，避免用户确认了模型原文却收到另一套匹配规则。
                    String label = WarframeSubscriptionUsageVO.describe(subscriptionInput.spec());
                    return requestConfirmation(turn,
                        new SubscriptionProposal(turn.actor, name, subscriptionInput, cost,
                            commandEventId(turn, name, subscriptionInput)),
                        command.descriptor().name() + "「" + label + "」，消耗 " + cost + " 积分");
                }
                if (tool == AgentTool.RIVEN_MARKET_UPLOAD
                    && (command.readOnly() || !agentCommandExecutor.checkAccess(turn.actor, command).allowed()))
                    return agentCommandExecutor.error("上传命令不可用或授权已失效");
                if ((!command.readOnly() && tool != AgentTool.RIVEN_MARKET_UPLOAD) || !turn.reserveBudget(tool, cost))
                    return agentCommandExecutor.error("命令不可自动执行或超过积分预算");
                // 候选选择和明确拒绝均未结算，归还本轮预算。超时等未知状态保留占用。
                String eventId = commandEventId(turn, name, input);
                ObjectNode output = agentCommandExecutor.execute(turn.actor, command, input, eventId);
                String status = output.path("status").asText();
                if (CommandResultStatus.REJECTED.name().equals(status)
                    || CommandResultStatus.INTERACTION.name().equals(status))
                    turn.releaseBudget(cost);
                if (turn.reviewing && tool == AgentTool.RIVEN_SPLICE
                    && CommandResultStatus.SUCCESS.name().equals(output.path("status").asText())) {
                    String slug = output.at("/blocks/0/data/references/guidance/weapon").asText("");
                    if (!slug.isBlank()) {
                        WarframeRivenReviewBasisDTO basis = warframeRivenReviewService.basis(slug);
                        output.set("review", objectMapper.valueToTree(basis));
                        if (basis.round() != null)
                            turn.reviewRounds.put(slug, basis.round());
                    }
                }
                return output;
            } catch (BusinessException invalid) {
                return agentCommandExecutor.error(invalid.getMessage());
            } catch (NoSuchElementException missing) {
                return agentCommandExecutor.error("命令未注册或群成员身份已失效");
            } catch (IllegalArgumentException invalid) {
                return agentCommandExecutor.error("工具参数不符合要求，请核对字段和数值范围");
            } catch (RuntimeException failure) {
                log.warn("工具调用失败 类型={}", failure.getClass().getSimpleName());
                return agentCommandExecutor.error("工具不可用或参数无效");
            }
        });
    }

    /** 仅返回本周缺口及受管选项，不创建确认码，也不将上报内容作为授权。 */
    private ObjectNode rotationOptions(AgentTool tool) {
        ObjectNode result = objectMapper.createObjectNode().put("status", "SUCCESS");
        if (tool == AgentTool.PROPOSE_DESCENDIA) {
            Map<String, List<String>> options = warframeDescendiaService.missingRewardOptions();
            result.set("options", objectMapper.valueToTree(options));
            return result.put("missing", !options.isEmpty());
        }
        if (tool == AgentTool.PROPOSE_ACRITHIS) {
            AcrithisVO vendor = warframeVendorRotationService.acrithis();
            result.put("limit", vendor.limit() - vendor.selected().size());
            result.set("options", objectMapper.valueToTree(vendor.options().stream()
                .filter(option -> !vendor.selected().contains(option)).map(AcrithisVO.OfferVO::name).toList()));
            return result.put("missing", vendor.selected().size() < vendor.limit());
        }
        NatahgasaCardVO vendor = warframeVendorRotationService.natahgasa();
        result.set("known",
            objectMapper.valueToTree(vendor.offers().stream().map(NatahgasaCardVO.OfferVO::name).toList()));
        result.set("needCosts", objectMapper.valueToTree(vendor.offers().stream().filter(item -> item.costs().isEmpty())
            .map(NatahgasaCardVO.OfferVO::name).toList()));
        return result.put("missing",
            vendor.offers().size() < 9 || vendor.offers().stream().anyMatch(item -> item.costs().isEmpty()));
    }

    /** 固定参数形状，禁止 JSON 类型强制转换或指定操作者。 */
    private WarframeRivenReviewDTO reviewInput(AgentTurn turn, JsonNode arguments) {
        List<String> fields = List.of("weapon", "reason", "round", "previous", "operation");
        if (arguments.size() != fields.size() + 3 || fields.stream().anyMatch(name -> !arguments.path(name).isTextual())
            || !arguments.path("round").asText().equals(turn.reviewRounds.get(arguments.path("weapon").asText())))
            throw new IllegalArgumentException("核验参数或轮次不符");
        for (String name : List.of("positive", "negative", "sources")) {
            JsonNode items = arguments.path(name);
            boolean sources = "sources".equals(name);
            if (!items.isArray() || items.size() > (sources ? 6 : 5) || ("positive".equals(name) && items.size() != 5)
                || (sources && items.isEmpty()))
                throw new IllegalArgumentException("核验列表无效");
            for (JsonNode item : items)
                if (!item.isTextual() || item.asText().isBlank() || item.asText().length() > (sources ? 512 : 100))
                    throw new IllegalArgumentException("核验内容无效");
        }
        return objectMapper.convertValue(arguments, WarframeRivenReviewDTO.class);
    }

    /**
     * 原命令回执和积分幂等键都使用 messageId。对规范化后的参数按固定顺序编码，避免拼接冲突。 RPC 编号、短期令牌和确认码都可能随重试变化，不能参与同一条原始消息的业务标识。
     */
    private String commandEventId(AgentTurn turn, String name, Object input) {
        String identity = objectMapper.createArrayNode().add(turn.requestKey).add(name)
            .add(objectMapper.<JsonNode>valueToTree(input)).toString();
        return "tool:" + UUID.nameUUIDFromBytes(identity.getBytes(StandardCharsets.UTF_8));
    }

    /** 建会话后群或成员绑定可能发生变化，旧轮次不得沿用之前的身份。 */
    private boolean isCurrentActor(Actor actor) {
        try {
            return actor.owns(agentCommandExecutor.actor(actor.source()));
        } catch (BusinessException | NoSuchElementException unavailable) {
            return false;
        }
    }

    /** 群管理员或聊天人格都不是后台授权，调用与确认均复核当前绑定。 */
    private boolean canMaintainWorld(Actor actor) {
        return actor.qq() != null && !actor.qq().isBlank()
            && rbacAccountService.hasPermissionForBoundQq(actor.qq(), WarframePermissions.WORLD_REFRESH);
    }

    /** 只刷新已发布的快照。人工补录和确认均走命令管线。 */
    private ObjectNode refreshRotation(AgentTurn turn, AgentTool tool, JsonNode arguments) {
        if (!isCurrentActor(turn.actor) || !canMaintainWorld(turn.actor))
            return agentCommandExecutor.error("请先绑定具有世界状态刷新权限的后台账号");
        if (!arguments.isEmpty())
            return agentCommandExecutor.error("刷新不接受参数");
        DescendiaRefreshDTO refresh =
            tool == AgentTool.REFRESH_DESCENDIA ? warframeDescendiaService.refreshReports() : null;
        WikiRefreshStatus status =
            refresh == null ? warframeVendorRotationService.refreshPublishedRotation() : refresh.status();
        if (status == WikiRefreshStatus.DISABLED)
            return agentCommandExecutor.error("Wiki 轮换源未启用");
        if (status == WikiRefreshStatus.FAILED)
            return agentCommandExecutor.error("Wiki 版本检查或下载失败，保留原有有效数据");
        if (refresh == null) {
            String summary = status == WikiRefreshStatus.UPDATED ? "已加载新版轮换快照，单项商品可能未变化" : "已检查轮换快照，没有新的发布版本";
            return objectMapper.createObjectNode().put("status", "SUCCESS").put("message", summary + "。")
                .put("snapshot", status.name());
        }
        String change = refresh.reportChanged() ? "本机已加载本周沉沦之地的新上报" : "已检查发布版，沉沦之地上报无变化";
        String message = "%s。按楼层和难度统计，本周采用 Wiki 上报 %d 项，人工确认 %d 项。人工优先，固定奖励不计入。".formatted(change, refresh.reported(),
            refresh.confirmed());
        return objectMapper.createObjectNode().put("status", "SUCCESS").put("message", message)
            .put("reportChanged", refresh.reportChanged()).put("reported", refresh.reported())
            .put("confirmed", refresh.confirmed());
    }

    /** 每轮最多一项，提案及确认码直接交给本人，禁止回传给模型。 */
    private ObjectNode requestConfirmation(AgentTurn turn, SubscriptionProposal proposal, String description) {
        String key = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        proposals.put(key, proposal);
        turn.proposed = true;
        String confirmation = "待确认：" + description + "。群内回复「nnm 确认 " + key + "」，Art Bot 回复「确认 " + key + "」。";
        return objectMapper.createObjectNode().put("status", "PENDING_CONFIRMATION").put("message", confirmation);
    }

    /** 命令名固定。带参查询复用原 parse，资料扩展只接受该视图明确声明的字段。 */
    private static Object queryInput(AgentTool tool, JsonNode arguments) {
        if (tool == AgentTool.MARKET)
            return marketInput(arguments);
        if (tool.parsesQuery()) {
            if (arguments.isEmpty() && tool.acceptsEmptyQuery())
                return "";
            if (arguments.size() != 1)
                throw new IllegalArgumentException("需要唯一的命令输入");
            JsonNode image = arguments.get("image");
            if (image != null && (tool == AgentTool.RIVEN_ANALYSE || tool == AgentTool.MARKET_BATCH_PRICE))
                return imageInput(tool, image);
            if (image != null && (!tool.rotationEntry() || !image.isObject() || image.size() != 1))
                throw new IllegalArgumentException("不支持该图片参数");
            String query =
                checkedText(image == null ? arguments.path("query") : image.path("entry"), tool.queryLimit());
            // 工具只能申请预览，确认必须从可信客户端的下一条本人消息进入。
            if (tool.rotationEntry() && query.contains("确认"))
                throw new IllegalArgumentException("仅接受补录文字");
            return query;
        }
        if (tool == AgentTool.WIKI || tool == AgentTool.CATALOG) {
            String keyword = checkedText(arguments.path("keyword"), 100);
            WarframeCatalogSection section = tool == AgentTool.CATALOG
                ? WarframeCatalogSection.valueOf(checkedText(arguments.path("type"), 32)) : null;
            boolean compare = section == WarframeCatalogSection.COMPARE_WEAPONS;
            String other = compare ? checkedText(arguments.path("other"), 100) : null;
            int page = !compare && arguments.has("page") ? integer(arguments.get("page"), 1, 20) : 1;
            boolean hasRank =
                (section == WarframeCatalogSection.GET_MOD || section == WarframeCatalogSection.GET_ARCANE)
                    && arguments.has("rank");
            Integer rank = hasRank ? integer(arguments.get("rank"), 0, 10) : null;
            int expected = compare ? 2 : 1 + (hasRank ? 1 : 0) + (arguments.has("page") ? 1 : 0);
            if (arguments.size() != expected + (section == null ? 0 : 1))
                throw new IllegalArgumentException("资料参数无效");
            if (tool == AgentTool.WIKI)
                return new WarframeWikiQuery(keyword, page, WarframeWikiSection.PAGE_CANDIDATES);
            return new WarframeCatalogQuery(keyword, page, section, rank, other);
        }
        if (!arguments.isEmpty())
            throw new IllegalArgumentException("该工具不接受参数");
        return null;
    }

    /** 将识图字段交给原有命令。批量查价保留截图格子语义，卡面数值仍由紫卡解析器统一校验。 */
    private static Object imageInput(AgentTool tool, JsonNode image) {
        if (!image.isObject())
            throw new IllegalArgumentException("需要识图字段");
        if (tool == AgentTool.MARKET_BATCH_PRICE) {
            JsonNode items = image.path("items");
            if (image.size() != 2 || !items.isArray() || items.isEmpty()
                || items.size() > WarframeMarketConstants.BATCH_PRICE_LIMIT
                || !image.path("rewardSelection").isBoolean())
                throw new IllegalArgumentException("需要逐格商品及奖励选择标记");
            List<String> names = new ArrayList<>();
            items.forEach(item -> names.add(checkedText(item, 100)));
            return new WarframeMarketBatchPriceQuery(List.of(),
                new WarframeMarketScreenshotDTO(names, image.path("rewardSelection").asBoolean()));
        }
        JsonNode attributes = image.path("attributes");
        if (!attributes.isArray() || attributes.isEmpty() || attributes.size() > 4
            || image.size() != 2 + (image.has("rank") ? 1 : 0) + (image.has("mastery") ? 1 : 0))
            throw new IllegalArgumentException("需要一张卡的武器和词条");
        StringBuilder card = new StringBuilder(checkedText(image.path("weapon"), 100));
        for (JsonNode attribute : attributes) {
            String value = checkedText(attribute.path("value"), 24);
            if (attribute.size() != 2 || !value.matches("[+−×xX-]?[0-9]+(?:[.][0-9]+)?[%％秒米xX×]?"))
                throw new IllegalArgumentException("词条数值无效");
            card.append(' ').append(value).append(' ').append(checkedText(attribute.path("name"), 50));
        }
        if (image.has("rank"))
            card.append(" 等级 ").append(integer(image.get("rank"), 0, 8));
        if (image.has("mastery"))
            card.append(" 段位 ").append(integer(image.get("mastery"), 0, 30));
        if (card.length() > tool.queryLimit())
            throw new IllegalArgumentException("卡面过长");
        return card.toString();
    }

    /** 防止宽松 JSON 转换将浮点、溢出或字符串解释为合法的页码和等级。 */
    private static int integer(JsonNode value, int min, int max) {
        if (!value.isIntegralNumber() || !value.canConvertToInt() || value.asInt() < min || value.asInt() > max)
            throw new IllegalArgumentException("数值超出范围");
        return value.asInt();
    }

    /** 用户文本只允许有界单行，不能通过附加字段修改工具调用身份。 */
    private static String checkedText(JsonNode value, int maxLength) {
        if (!value.isTextual() || value.textValue().isBlank() || value.textValue().length() > maxLength
            || value.textValue().chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("文本参数无效");
        return value.textValue().strip();
    }

    /** 结构化输入跳过文本解析，显式限制字段、类型、平台与分页。 */
    private static WarframeMarketCommandDTO marketInput(JsonNode arguments) {
        String item = checkedText(arguments.path("itemInput"), 100);
        String platform = arguments.path("platform").asText("pc");
        int page = arguments.path("page").asInt(1);
        if (!MARKET_FIELDS.containsAll(arguments.properties().stream().map(Map.Entry::getKey).toList())
            || arguments.has("platform") && !arguments.get("platform").isTextual()
            || arguments.has("filter") && !arguments.get("filter").isTextual()
            || !AgentTool.PLATFORMS.contains(platform) || page < 1 || page > 20
            || arguments.has("page")
                && (!arguments.get("page").isIntegralNumber() || !arguments.get("page").canConvertToInt())
            || arguments.has("maxLevel") && !arguments.get("maxLevel").isBoolean())
            throw new IllegalArgumentException("市场参数无效");
        return new WarframeMarketCommandDTO(item, platform, OrderFilter.valueOf(arguments.path("filter").asText("ALL")),
            arguments.path("maxLevel").asBoolean(false), page, null);
    }
}
