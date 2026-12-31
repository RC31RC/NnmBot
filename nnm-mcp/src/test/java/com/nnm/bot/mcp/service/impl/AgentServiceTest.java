package com.nnm.bot.mcp.service.impl;

import com.nnm.bot.mcp.constant.AgentTool;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.nnm.bot.admin.pojo.dto.system.UserProfileSnapshotDTO;
import com.nnm.bot.admin.pojo.entity.system.SysRole;
import com.nnm.bot.admin.pojo.entity.system.SysUser;
import com.nnm.bot.admin.repository.system.SysUserRepository;
import com.nnm.bot.core.group.domain.BotGroupMember;
import java.time.LocalDateTime;
import com.nnm.bot.admin.service.auth.RbacAccountService;
import com.nnm.bot.admin.service.bot.command.impl.DatabaseCommandAccessPolicy;
import com.nnm.bot.admin.service.system.UserProfileService;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.response.PageResult;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeWatchErrorCode;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.channel.topology.BotTopologySnapshot;
import com.nnm.bot.core.group.constant.BotGroupErrorCode;
import com.nnm.bot.core.group.domain.BotGroup;
import com.nnm.bot.core.group.service.BotGroupCommandContext;
import com.nnm.bot.core.group.service.BotGroupCommandContextResolver;
import com.nnm.bot.core.group.service.BotGroupMemberIdentityResolver;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.SenderGroupRole;
import com.nnm.bot.core.messaging.constant.BotMessageScope;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.plugin.api.CommandAccessDecision;
import com.nnm.bot.core.plugin.api.CommandCostConfigurationDTO;
import com.nnm.bot.core.plugin.api.CommandDescriptor;
import com.nnm.bot.core.plugin.api.CommandExecutionConfigurationDTO;
import com.nnm.bot.core.plugin.api.CommandPolicyDTO;
import com.nnm.bot.core.plugin.api.CommandTrigger;
import com.nnm.bot.core.plugin.execution.CommandCall;
import com.nnm.bot.core.plugin.execution.CommandDispatcher;
import com.nnm.bot.core.plugin.execution.CommandExecutionContext;
import com.nnm.bot.core.plugin.execution.GroupCommandCoordinator;
import com.nnm.bot.core.plugin.execution.PreparedCommand;
import com.nnm.bot.core.plugin.registry.CommandRegistry;
import com.nnm.bot.core.plugin.registry.RuntimeCommand;
import com.nnm.bot.mcp.config.AgentProperties;
import com.nnm.bot.mcp.pojo.dto.AgentSessionDTO;
import com.nnm.bot.mcp.service.impl.AgentCommandExecutor.Actor;
import com.nnm.bot.warframe.constant.WarframeWikiSection;
import com.nnm.bot.warframe.constant.WarframeCatalogSection;
import com.nnm.bot.warframe.persistent.official.pojo.query.reference.WarframeCatalogQuery;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketScreenshotDTO;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketBatchPriceQuery;
import com.nnm.bot.warframe.plugin.persistent.official.reference.CatalogPlugin;
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeSubscriptionValidationService;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeWikiPageDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionCommandDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.query.reference.WarframeWikiQuery;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeWikiSearchService;
import com.nnm.bot.warframe.persistent.official.pojo.vo.reference.WarframeCatalogVO.NameVO;
import com.nnm.bot.warframe.persistent.official.service.reference.WarframeCatalogService;
import com.nnm.bot.warframe.plugin.persistent.official.reference.WikiPlugin;
import com.nnm.bot.warframe.plugin.persistent.official.rewards.RelicsPlugin;
import com.nnm.bot.warframe.plugin.runtime.arbitration.ArbitrationPlugin;
import com.nnm.bot.warframe.plugin.runtime.market.MarketPlugin;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.OrderFilter;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketOrderPageDTO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketItemMatcher;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketService;
import com.nnm.bot.warframe.runtime.constant.ArbitrationConstants.QueryType;
import com.nnm.bot.warframe.runtime.constant.WikiRefreshStatus;
import com.nnm.bot.warframe.runtime.pojo.dto.arbitration.ArbitrationScheduleDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.arbitration.ArbitrationScheduleEntryDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketCommandDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.DescendiaRefreshDTO;
import com.nnm.bot.warframe.runtime.service.arbitration.WarframeArbitrationService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeDescendiaService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeRotationEntryService;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenReviewService;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenReviewBasisDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenReviewBasisDTO.FamilyDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenReviewDTO;
import java.util.Map;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.cache2k.Cache;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

/** 用可计数的命令执行边界验证预算及写入确认流程。 */
class AgentServiceTest {
    private final AgentProperties agentProperties = new AgentProperties();
    private final WarframeSubscriptionValidationService subscriptionValidator =
        mock(WarframeSubscriptionValidationService.class);
    private final AgentServiceImpl agentService = new AgentServiceImpl();
    private final AgentCommandExecutor agentCommandExecutor = mock(AgentCommandExecutor.class);
    private final RbacAccountService permissions = mock(RbacAccountService.class);
    private final WarframeDescendiaService rewards = mock(WarframeDescendiaService.class);
    private final WarframeRotationEntryService entries = mock(WarframeRotationEntryService.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final RuntimeCommand command = mock(RuntimeCommand.class);
    private final BotMessageContext context =
        BotMessageContext.of(BotPlatform.ONEBOT, BotMessageScope.GROUP, "bot", "u", "g", "parent", "", "", null)
            .withExecution(new CommandExecutionContext(
                new BotTopologySnapshot.Group(1L, "群", "", true, "g", null, null, 1L), null, List.of(), null));
    private final Actor owner = new Actor(context, 1, 2L, "123");
    private final AgentTurn turn = new AgentTurn(owner, "test-request", Instant.now().plusSeconds(60), 6, 20);

    /** 只替换工具下游，不访问真实模型或用户数据。 */
    @BeforeEach
    @SuppressWarnings("unchecked")
    void openTurn() {
        agentProperties.setSecret("x".repeat(32));
        ReflectionTestUtils.setField(agentService, "warframeSubscriptionValidationService", subscriptionValidator);
        ReflectionTestUtils.setField(agentService, "agentProperties", agentProperties);
        ReflectionTestUtils.setField(agentService, "objectMapper", objectMapper);
        ReflectionTestUtils.setField(agentService, "agentCommandExecutor", agentCommandExecutor);
        ReflectionTestUtils.setField(agentService, "rbacAccountService", permissions);
        ReflectionTestUtils.setField(agentService, "warframeDescendiaService", rewards);
        when(agentCommandExecutor.checkAccess(any(), any())).thenReturn(CommandAccessDecision.permit());
        ReflectionTestUtils.setField(agentService, "warframeRotationEntryService", entries);
        agentService.initialize();
        Cache<String, AgentTurn> turns = (Cache<String, AgentTurn>)ReflectionTestUtils.getField(agentService, "turns");
        turns.put("token", turn);
        CommandDescriptor defaultDescriptor = mock(CommandDescriptor.class);
        when(command.descriptor()).thenReturn(defaultDescriptor);
        when(agentCommandExecutor.command(anyString())).thenReturn(command);
        when(agentCommandExecutor.configuredCostPoints(command)).thenReturn(7L);
        when(agentCommandExecutor.error(anyString()))
            .thenReturn(objectMapper.createObjectNode().put("status", "REJECTED"));
        when(agentCommandExecutor.execute(eq(owner), eq(command), any(), anyString()))
            .thenReturn(objectMapper.createObjectNode().put("status", "SUCCESS").put("message", "完成"));
    }

    /** 释放本轮缓存。 */
    @AfterEach
    void closeTurn() {
        agentService.close();
    }

    /** 两种平台都只使用建会话时的角色，重放不能提权，追问不继承上一条消息的群主身份。 */
    @Test
    @SuppressWarnings("unchecked")
    void usesOnlyCurrentAdapterRoleWithoutJavaIngress() {
        when(agentCommandExecutor.actor(any())).thenAnswer(call -> new Actor(call.getArgument(0), 1, 2L, "123"));
        Cache<String, AgentTurn> turns = (Cache<String, AgentTurn>)ReflectionTestUtils.getField(agentService, "turns");
        for (BotPlatform platform : List.of(BotPlatform.ONEBOT, BotPlatform.QQ_OFFICIAL)) {
            AgentSessionDTO message = new AgentSessionDTO(null, platform, "123", "u", "g", "first", "admin", null);
            String token = agentService.openSession(message).path("token").asText();
            AgentSessionDTO replay = new AgentSessionDTO(null, platform, "123", "u", "g", "first", "owner", null);
            assertThat(agentService.openSession(replay).path("status").asText()).isEqualTo("DUPLICATE");
            assertThat(turns.peek(token).actor.source().forMcpCommand("child", "fissures").senderGroupRole())
                .isEqualTo(SenderGroupRole.ADMIN);
            AgentSessionDTO followUp = new AgentSessionDTO(null, platform, "123", "u", "g", "second", null, null);
            String nextToken = agentService.openSession(followUp).path("token").asText();
            assertThat(turns.peek(nextToken).actor.source().senderGroupRole()).isNull();
        }
    }

    /** 没有可用成员时仍按真实命令策略返回公开目录，订阅、后台委托及维护不会因此放行。 */
    @Test
    void publicToolsDoNotRequireARegisteredMember() {
        BotGroupCommandContextResolver groupResolver = mock(BotGroupCommandContextResolver.class);
        BotGroupMemberIdentityResolver memberResolver = mock(BotGroupMemberIdentityResolver.class);
        BotGroup group = new BotGroup();
        group.setId(1L);
        when(groupResolver.resolve(any())).thenReturn(Optional.of(new BotGroupCommandContext(group, null)));
        DatabaseCommandAccessPolicy policy = new DatabaseCommandAccessPolicy();
        AgentCommandExecutor executor = new AgentCommandExecutor();
        for (Object target : List.of(policy, executor)) {
            ReflectionTestUtils.setField(target, "botGroupCommandContextResolver", groupResolver);
            ReflectionTestUtils.setField(target, "botGroupMemberIdentityResolver", memberResolver);
        }
        CommandRegistry registry = mock(CommandRegistry.class);
        ReflectionTestUtils.setField(executor, "commandAccessPolicy", policy);
        ReflectionTestUtils.setField(executor, "commandRegistry", registry);
        ReflectionTestUtils.setField(policy, "commandRegistry", registry);
        ReflectionTestUtils.setField(executor, "objectMapper", objectMapper);
        ReflectionTestUtils.setField(agentService, "agentCommandExecutor", executor);
        for (String code : List.of("fissures", "subscribe", "unsubscribe", "watch-list")) {
            boolean memberRequired = !code.equals("fissures");
            CommandPolicyDTO commandPolicy = new CommandPolicyDTO(true, false, Set.of(), Set.of(), "", memberRequired,
                CommandCostConfigurationDTO.free());
            CommandDescriptor descriptor = mock(CommandDescriptor.class);
            when(descriptor.code()).thenReturn(code);
            CommandExecutionConfigurationDTO configuration =
                new CommandExecutionConfigurationDTO(true, List.of(), "", 0, false, false, commandPolicy);
            RuntimeCommand runtimeCommand = mock(RuntimeCommand.class);
            when(runtimeCommand.descriptor()).thenReturn(descriptor);
            when(runtimeCommand.configuration()).thenReturn(configuration);
            when(runtimeCommand.readOnly()).thenReturn(!code.contains("subscribe"));
            when(registry.command(code)).thenReturn(Optional.of(runtimeCommand));
        }
        for (BotPlatform platform : List.of(BotPlatform.ONEBOT, BotPlatform.QQ_OFFICIAL)) {
            AgentSessionDTO request = new AgentSessionDTO(null, platform, "123", "u", "g", "public", null, null);
            String token = agentService.openSession(request).path("token").asText();
            assertThat(token).isNotEmpty();
            assertThat(agentService.listTools(token)).extracting(tool -> tool.get("name")).containsExactly("fissures");
            JsonNode denied =
                agentService.invoke(token, "a", "subscribe", objectMapper.createObjectNode().put("condition", "奸商"));
            assertThat(denied.path("status").asText()).isEqualTo("REJECTED");
            assertThat(denied.path("message").asText()).isEqualTo((platform == BotPlatform.QQ_OFFICIAL
                ? BotGroupErrorCode.QQ_BINDING_REQUIRED : BotGroupErrorCode.MEMBER_RECORD_REQUIRED).getMessage());
            AgentSessionDTO connect = new AgentSessionDTO(null, platform, "123", "u", "g", "web", "owner", "连接后台");
            assertThat(agentService.openSession(connect).path("status").asText()).isEqualTo("REJECTED");
        }
        when(groupResolver.resolve(any())).thenReturn(Optional.empty());
        assertThat(groupSession("unknown", null).has("token")).isFalse();
        verifyNoInteractions(permissions);
    }

    /** 目录和直接调用都要验证开放范围，同策略的命令只预检一次。 */
    @Test
    void filtersToolsAndDeniesDirectInvocationWhenGroupIsDisabled() {
        when(agentCommandExecutor.actor(context)).thenReturn(owner);
        when(command.configuration()).thenReturn(CommandExecutionConfigurationDTO.defaults());
        when(command.readOnly()).thenReturn(true);
        assertThat(agentService.listTools("token")).extracting(tool -> tool.get("name"))
            .contains("fissures", "market", "subscribe").doesNotContain("refresh-descendia");
        verify(agentCommandExecutor, times(2)).checkAccess(owner, command);
        agentProperties.getTools().setWorldState(false);
        agentProperties.getTools().setSubscription(false);
        assertThat(agentService.listTools("token")).extracting(tool -> tool.get("name")).contains("market")
            .doesNotContain("fissures", "subscribe", "steel-fissures");
        assertThat(
            agentService.invoke("token", "a", "fissures", objectMapper.createObjectNode()).path("status").asText())
            .isEqualTo("REJECTED");
        assertThat(
            agentService.invoke("token", "b", "subscribe", objectMapper.createObjectNode().put("condition", "奸商"))
                .path("status").asText())
            .isEqualTo("REJECTED");
        assertThat(turn.remainingQueryBudget).isEqualTo(20);
        verify(agentCommandExecutor, never()).execute(any(), any(), any(), anyString());
        when(agentCommandExecutor.checkAccess(owner, command)).thenReturn(CommandAccessDecision.denied("无权使用"));
        assertThat(agentService.listTools("token")).isEmpty();
        when(agentCommandExecutor.actor(context)).thenThrow(new NoSuchElementException());
        assertThat(agentService.listTools("token")).isEmpty();
    }

    /** 目录复用不可变参数契约，但新标价、触发词和角色门槛都必须按本轮快照重新读取。 */
    @Test
    void advertisesCurrentMetadataWithoutCachingGrants() {
        when(agentCommandExecutor.actor(context)).thenReturn(owner);
        when(command.configuration()).thenReturn(CommandExecutionConfigurationDTO.defaults());
        when(command.readOnly()).thenReturn(true);
        when(command.descriptor().lookupTriggers()).thenReturn(List.of(new CommandTrigger("wm", null)));
        JsonNode catalog = objectMapper.valueToTree(agentService.listTools("token"));
        JsonNode market = catalog.get(0);
        assertThat(market.path("name").asText()).isEqualTo("market");
        assertThat(market.at("/_meta/nnm/triggers/0").asText()).isEqualTo("wm");
        assertThat(market.at("/_meta/nnm/costPoints").asLong()).isEqualTo(7);
        assertThat(market.at("/_meta/nnm/publicQuery").asBoolean()).isTrue();
        assertThat(market.at("/inputSchema/properties/itemInput/description").asText()).contains("别名");
        assertThat(catalog.get(catalog.size() - 1).at("/_meta/nnm/requiresConfirmation").asBoolean()).isTrue();
        when(agentCommandExecutor.configuredCostPoints(command)).thenReturn(0L);
        when(command.descriptor().lookupTriggers()).thenReturn(List.of(new CommandTrigger("新别名", null)));
        JsonNode changed = objectMapper.valueToTree(agentService.listTools("token"));
        assertThat(changed.at("/0/_meta/nnm/costPoints").asLong(-1)).isZero();
        assertThat(changed.at("/0/_meta/nnm/triggers/0").asText()).isEqualTo("新别名");
        verify(agentCommandExecutor, never()).execute(any(), any(), any(), anyString());
    }

    /** 用法跟随插件和当轮首选触发词。读取帮助不触发业务或积分结算。 */
    @Test
    void advertisesRelicExamplesWithoutQueryingRelics() {
        when(agentCommandExecutor.actor(context)).thenReturn(owner);
        when(agentCommandExecutor.command(anyString())).thenThrow(new NoSuchElementException());
        doReturn(command).when(agentCommandExecutor).command("relics");
        when(command.configuration()).thenReturn(CommandExecutionConfigurationDTO.defaults());
        when(command.readOnly()).thenReturn(true);
        when(command.descriptor().preferredTrigger()).thenReturn("查遗物");
        doReturn(new RelicsPlugin()).when(command).plugin();
        JsonNode catalog = objectMapper.valueToTree(agentService.listTools("token"));
        assertThat(catalog.at("/0/_meta/nnm/usage").asText()).contains("查遗物 后纪 M5", "查遗物 小丑", "Mirage Prime 系统");
        assertThat(catalog.at("/0/description").asText()).contains("原称", "parts", "relics");
        verify(agentCommandExecutor, never()).execute(any(), any(), any(), anyString());
        assertThat(turn.remainingQueryBudget).isEqualTo(20);
    }

    /** 模型读网页期间即使管理员调整标价，也不能按新价格执行已展示为免费的工具。 */
    @Test
    void rejectsNewChargeAfterFreeToolWasListed() {
        when(agentCommandExecutor.actor(context)).thenReturn(owner);
        when(command.configuration()).thenReturn(CommandExecutionConfigurationDTO.defaults());
        when(command.readOnly()).thenReturn(true);
        when(agentCommandExecutor.configuredCostPoints(command)).thenReturn(0L);
        assertThat(agentService.listTools("token")).extracting(tool -> tool.get("name")).contains("catalog");
        when(agentCommandExecutor.configuredCostPoints(command)).thenReturn(7L);
        agentService.listTools("token");
        ObjectNode keyword = objectMapper.createObjectNode().put("keyword", "盲怒");
        assertThat(
            agentService.invoke("token", "lookup", "catalog", keyword.put("type", "GET_MOD")).path("status").asText())
            .isEqualTo("REJECTED");
        verify(agentCommandExecutor, never()).execute(any(), any(), any(), anyString());
        assertThat(turn.remainingQueryBudget).isEqualTo(20);
    }

    /** RPC 重试和重复决策只扣一次预算，另一件物品独立执行，超限请求不下发。 */
    @Test
    void limitsDistinctQueriesWithinOneMessage() {
        when(command.readOnly()).thenReturn(true);
        ObjectNode input = objectMapper.createObjectNode().put("itemInput", "充沛");
        for (String id : List.of("a", "a", "b"))
            assertThat(agentService.invoke("token", id, "market", input).path("status").asText()).isEqualTo("SUCCESS");
        agentService.invoke("token", "defaults", "market",
            input.deepCopy().put("page", 1).put("maxLevel", false).put("platform", "pc").put("filter", "ALL"));
        agentService.invoke("token", "c", "market", input.deepCopy().put("itemInput", "保卫者"));
        assertThat(agentService.invoke("token", "d", "market", input.deepCopy().put("itemInput", "其他")).path("status")
            .asText()).isEqualTo("REJECTED");
        verify(agentCommandExecutor, times(2)).execute(eq(owner), eq(command), any(WarframeMarketCommandDTO.class),
            startsWith("tool:"));
        assertThat(turn.remainingQueryBudget).isEqualTo(6);
    }

    /** 缓存回收后新建令牌，平台原消息与规范化参数仍能产生相同的命令回执。 */
    @Test
    void keepsChildIdStableAcrossSessionReplayAndDistinctAcrossRequests() {
        when(agentCommandExecutor.actor(any())).thenReturn(owner);
        when(command.readOnly()).thenReturn(true);
        ObjectNode input = objectMapper.createObjectNode().put("itemInput", "充沛");
        String first = groupSession("same", null).path("token").asText();
        agentService.invoke(first, "first", "market", input);
        agentService.close();
        ReflectionTestUtils.setField(agentService, "warframeRotationEntryService", entries);
        agentService.initialize();
        String replay = groupSession("same", null).path("token").asText();
        assertThat(replay).isNotEqualTo(first);
        agentService.invoke(replay, "new", "market", input.deepCopy().put("page", 1));
        agentService.invoke(replay, "other", "market", input.deepCopy().put("page", 2));
        String next = groupSession("next", null).path("token").asText();
        agentService.invoke(next, "first", "market", input);
        ArgumentCaptor<String> eventIds = ArgumentCaptor.forClass(String.class);
        verify(agentCommandExecutor, times(4)).execute(eq(owner), eq(command), any(), eventIds.capture());
        List<String> ids = eventIds.getAllValues();
        assertThat(ids.get(0)).isEqualTo(ids.get(1));
        assertThat(ids.subList(1, 4)).doesNotHaveDuplicates();
    }

    /** 被原命令拒绝的请求不会消耗自动调用额度，也不会因更换 RPC 编号再次执行。 */
    @Test
    void reusesCommandRejectionWithoutConsumingBudget() {
        when(command.readOnly()).thenReturn(true);
        ObjectNode denied = objectMapper.createObjectNode().put("status", "REJECTED").put("message", "冷却中");
        when(agentCommandExecutor.execute(eq(owner), eq(command), isNull(), anyString())).thenReturn(denied);
        for (String id : List.of("a", "b"))
            assertThat(agentService.invoke("token", id, "fissures", objectMapper.createObjectNode())).isEqualTo(denied);
        verify(agentCommandExecutor).execute(eq(owner), eq(command), isNull(), startsWith("tool:"));
        assertThat(turn.remainingQueryBudget).isEqualTo(20);
    }

    /** 同一次选品回执可重放，不扣掉后续选定商品时需要的查询预算。 */
    @Test
    void reusesInteractionWithoutConsumingBudget() {
        when(command.readOnly()).thenReturn(true);
        ObjectNode choices = objectMapper.createObjectNode().put("status", "INTERACTION");
        choices.putArray("choices").addObject().put("label", "赋能·充沛").put("query", "arcane_energize pc");
        choices.withArray("choices").addObject().put("label", "充沛射击").put("query", "energizing_shot pc");
        when(agentCommandExecutor.execute(eq(owner), eq(command), any(), anyString())).thenReturn(choices);
        ObjectNode input = objectMapper.createObjectNode().put("itemInput", "充沛");
        for (String id : List.of("a", "b"))
            assertThat(agentService.invoke("token", id, "market", input)).isEqualTo(choices);
        verify(agentCommandExecutor).execute(eq(owner), eq(command), any(), startsWith("tool:"));
        assertThat(turn.remainingQueryBudget).isEqualTo(20);
    }

    /** 目录拒绝的条件不签发确认码，不走命令提交。 */
    @Test
    void rejectsUnknownBountyBeforeIssuingConfirmation() {
        doThrow(new BusinessException(WarframeWatchErrorCode.BOUNTY_FILTER_UNKNOWN)).when(subscriptionValidator)
            .validate(any());
        JsonNode proposal = agentService.invoke("token", "a", "subscribe",
            objectMapper.createObjectNode().put("condition", "扎里曼 歼灭 不存在的目标"));
        assertThat(proposal.path("status").asText()).isEqualTo("REJECTED");
        assertThat(turn.proposed).isFalse();
        verify(agentCommandExecutor).error(WarframeWatchErrorCode.BOUNTY_FILTER_UNKNOWN.getMessage());
        verify(agentCommandExecutor, never()).execute(any(), any(), any(), anyString());
    }

    /** 授权后的工具定义要覆盖所有开放主题和关键组合限制。 */
    @Test
    void exposesSubscriptionGrammarThroughMcp() {
        for (AgentTool tool : List.of(AgentTool.SUBSCRIBE, AgentTool.CANCEL)) {
            JsonNode definition = objectMapper.valueToTree(tool.definition(null, 0, ""));
            String help = definition.at("/inputSchema/properties/condition/description").asText();
            for (WarframeSubscriptionTopic topic : WarframeSubscriptionTopic.configurableTopics())
                assertThat(help).contains(topic.getLabel());
            assertThat(help).contains("仲裁 B级及以上 拦截", "扎里曼 歼灭 唤醒 休眠 天使", "各自独立");
        }
    }

    /** 预览和最终提交复用同一份星图及评级条件。 */
    @Test
    void previewsCombinedArbitration() {
        CommandDescriptor descriptor = mock(CommandDescriptor.class);
        when(command.descriptor()).thenReturn(descriptor);
        when(descriptor.name()).thenReturn("订阅");
        JsonNode proposal = agentService.invoke("token", "a", "subscribe",
            objectMapper.createObjectNode().put("condition", "仲裁 拦截 B级及以上"));
        assertThat(proposal.path("message").asText()).contains("仲裁 · B级及以上 · 拦截");
        verify(subscriptionValidator).validate(WarframeSubscriptionCommandDTO.parse("仲裁 B级及以上 拦截", false).spec());
    }

    /** 预览展示与通知一致的条件，不能只回显模型提交的空格。 */
    @Test
    void bountyProposalShowsEffectiveConjunction() {
        CommandDescriptor descriptor = mock(CommandDescriptor.class);
        when(command.descriptor()).thenReturn(descriptor);
        when(descriptor.name()).thenReturn("订阅");
        String arguments = "扎里曼 歼灭 唤醒一个休眠的天使并击败它";
        JsonNode proposal =
            agentService.invoke("token", "a", "subscribe", objectMapper.createObjectNode().put("condition", arguments));
        assertThat(proposal.path("status").asText()).isEqualTo("PENDING_CONFIRMATION");
        assertThat(proposal.path("message").asText()).contains("扎里曼 · 歼灭 · 唤醒一个休眠的天使并击败它");
        verify(subscriptionValidator).validate(WarframeSubscriptionCommandDTO.parse(arguments, false).spec());
    }

    /** 提案和他人尝试均不触发写插件，本人只能确认一次。 */
    @Test
    void onlyOwnerCanConsumeProposalOnce() {
        CommandDescriptor descriptor = mock(CommandDescriptor.class);
        when(command.descriptor()).thenReturn(descriptor);
        when(descriptor.name()).thenReturn("订阅");
        ObjectNode input = objectMapper.createObjectNode().put("condition", "奸商");
        assertThat(agentService.invoke("token", "a", "subscribe", input).path("status").asText())
            .isEqualTo("PENDING_CONFIRMATION");
        JsonNode replay = agentService.invoke("token", "a", "subscribe", input);
        String key = replay.path("message").asText().split("nnm 确认 ")[1].substring(0, 16);
        String confirmation = "确认 " + key;
        when(agentCommandExecutor.actor(any())).thenReturn(new Actor(context, 1, 3L, "234"), owner);
        assertThat(groupSession("m1", confirmation).path("status").asText()).isEqualTo("REJECTED");
        verify(agentCommandExecutor, never()).execute(any(), any(), any(), anyString());
        assertThat(groupSession("m2", confirmation).path("status").asText()).isEqualTo("SUCCESS");
        assertThat(groupSession("m3", confirmation).path("status").asText()).isEqualTo("REJECTED");
        verify(agentCommandExecutor).execute(eq(owner), eq(command), any(WarframeSubscriptionCommandDTO.class),
            startsWith("tool:"));
    }

    /** 关闭会话后重连重放同一消息也不再签发新的令牌。 */
    @Test
    void deduplicatesOriginalMessageAfterReconnect() {
        when(agentCommandExecutor.actor(any())).thenReturn(owner);
        String token = groupSession("m1", null).path("token").asText();
        assertThat(agentService.active(token)).isTrue();
        agentService.closeSession(token);
        assertThat(agentService.active(token)).isFalse();
        assertThat(groupSession("m1", null).path("status").asText()).isEqualTo("DUPLICATE");
        assertThat(groupSession("m2", null).has("token")).isTrue();
    }

    /** 后台必须先由本人在群里授权，票据一次有效，撤销后尚未使用的票据也作废。 */
    @Test
    void exchangesOnlyCurrentDelegationOnce() {
        UserProfileService userProfileService = mock(UserProfileService.class);
        ReflectionTestUtils.setField(agentService, "userProfileService", userProfileService);
        when(userProfileService.profile(7)).thenReturn(new UserProfileSnapshotDTO("test", null, "123"));
        when(agentCommandExecutor.actor(any())).thenAnswer(call -> new Actor(call.getArgument(0), 1, 2L, "123"));
        assertThat(agentService.issueTicket(7).ticket()).isNull();
        agentService.openSession(new AgentSessionDTO(null, BotPlatform.ONEBOT, "123", "u", "g", "m1", "owner", "连接后台"));
        UUID ticket = agentService.issueTicket(7).ticket();
        AgentSessionDTO web = new AgentSessionDTO(ticket, null, null, null, null, null, null, null);
        AgentSessionDTO forged = new AgentSessionDTO(ticket, BotPlatform.ONEBOT, "123", "u", "g", "x", null, null);
        assertThat(agentService.openSession(forged).has("token")).isFalse();
        AgentSessionDTO forgedRole = new AgentSessionDTO(ticket, null, null, null, null, null, "owner", null);
        assertThat(agentService.openSession(forgedRole).has("token")).isFalse();
        assertThat(agentService.openSession(web).has("token")).isTrue();
        verify(agentCommandExecutor).actor(argThat(source -> source.senderGroupRole() == SenderGroupRole.OWNER));
        verify(agentCommandExecutor).actor(argThat(source -> source.senderGroupRole() == null));
        assertThat(agentService.openSession(web).has("token")).isFalse();
        UUID pending = agentService.issueTicket(7).ticket();
        groupSession("m2", "断开后台");
        assertThat(agentService.openSession(new AgentSessionDTO(pending, null, null, null, null, null, null, null))
            .has("token")).isFalse();
    }

    /** 两条网页问题可使用同一群委托，但不能共享原始连接消息的业务回执。 */
    @Test
    void scopesWebCommandIdsToOneTicketPerQuestion() {
        UserProfileService userProfileService = mock(UserProfileService.class);
        ReflectionTestUtils.setField(agentService, "userProfileService", userProfileService);
        when(userProfileService.profile(7)).thenReturn(new UserProfileSnapshotDTO("test", null, "123"));
        when(agentCommandExecutor.actor(any())).thenReturn(owner);
        when(command.readOnly()).thenReturn(true);
        when(agentCommandExecutor.execute(any(), eq(command), isNull(), anyString()))
            .thenReturn(objectMapper.createObjectNode().put("status", "SUCCESS"));
        groupSession("connect", "连接后台");
        for (int question = 0; question < 2; question++) {
            UUID ticket = agentService.issueTicket(7).ticket();
            AgentSessionDTO web = new AgentSessionDTO(ticket, null, null, null, null, null, null, null);
            String token = agentService.openSession(web).path("token").asText();
            assertThat(token).isNotEmpty();
            agentService.invoke(token, "first", "fissures", objectMapper.createObjectNode());
            agentService.invoke(token, "retry", "fissures", objectMapper.createObjectNode());
        }
        ArgumentCaptor<String> eventIds = ArgumentCaptor.forClass(String.class);
        verify(agentCommandExecutor, times(2)).execute(any(), eq(command), isNull(), eventIds.capture());
        assertThat(eventIds.getAllValues()).doesNotHaveDuplicates();
    }

    /** 刷新只检查已发布快照，不能传入 URL，失败不得返回更新成功。 */
    @Test
    void checksRefreshAuthorityAndDeduplicates() {
        when(agentCommandExecutor.actor(any())).thenReturn(owner);
        ObjectNode empty = objectMapper.createObjectNode();
        assertThat(agentService.invoke("token", "a", "refresh-descendia", empty).path("status").asText())
            .isEqualTo("REJECTED");
        verifyNoInteractions(rewards);
        when(permissions.hasPermissionForBoundQq("123", "warframe:world:refresh")).thenReturn(true);
        when(rewards.refreshReports()).thenReturn(new DescendiaRefreshDTO(WikiRefreshStatus.UPDATED, true, 7, 1),
            new DescendiaRefreshDTO(WikiRefreshStatus.FAILED, false, 7, 1));
        assertThat(agentService.invoke("token", "b", "refresh-descendia", empty.deepCopy().put("url", "x"))
            .path("status").asText()).isEqualTo("REJECTED");
        // 授权变化不重放本轮已拒绝的操作，下一条新消息才可发起刷新。
        assertThat(agentService.invoke("token", "c", "refresh-descendia", empty).path("status").asText())
            .isEqualTo("REJECTED");
        String authorized = groupSession("authorized", null).path("token").asText();
        for (String id : List.of("c", "c", "d"))
            assertThat(agentService.invoke(authorized, id, "refresh-descendia", empty).path("reported").asInt())
                .isEqualTo(7);
        verify(rewards).refreshReports();
        String next = groupSession("again", null).path("token").asText();
        assertThat(agentService.invoke(next, "a", "refresh-descendia", empty).path("status").asText())
            .isEqualTo("REJECTED");
        verify(agentCommandExecutor, never()).execute(any(), any(), any(), anyString());
    }

    /** 缺项读取也需要实时授权，查询不占用预览名额。 */
    @Test
    void queriesRotationOptionsBeforePreview() {
        when(command.configuration()).thenReturn(CommandExecutionConfigurationDTO.defaults());
        when(rewards.missingRewardOptions()).thenReturn(Map.of("钢铁2", List.of("内融核心×1")));
        JsonNode query = objectMapper.createObjectNode().put("query", "本周候选");
        JsonNode response = agentService.invoke("token", "lookup", "propose-descendia-reward", query);
        assertThat(response.path("missing").asBoolean()).isTrue();
        assertThat(response.at("/options/钢铁2/0").asText()).isEqualTo("内融核心×1");
        verify(agentCommandExecutor, never()).execute(any(), any(), any(), anyString());
        assertThat(agentService.invoke("token", "preview", "propose-descendia-reward",
            objectMapper.createObjectNode().put("query", "钢铁 第2层 奖励为 内融核心")).path("status").asText())
            .isEqualTo("PENDING_CONFIRMATION");
    }

    /** 补录工具只传文字，确认码必须来自用户下一条消息。 */
    @ParameterizedTest
    @ValueSource(
        strings = {"propose-descendia-reward", "propose-acrithis", "propose-natahgasa", "propose-weapon-bonus"})
    void delegatesTextPreviewAndConfirmationToSameCommand(String code) {
        when(agentCommandExecutor.actor(any())).thenReturn(owner);
        String query = switch (code) {
            case "propose-descendia-reward" -> "普通 第2层 奖励为 内融核心";
            case "propose-natahgasa" -> "2026-12-28 赤毒*20000*5=材料甲*10+材料乙*20";
            case "propose-acrithis" -> "商品甲、商品乙";
            default -> "武器 火焰 52.8%";
        };
        String key = "1234567890abcdef";
        String control = "确认 " + key;
        for (JsonNode invalid : List.of(objectMapper.createObjectNode().put("fromImage", true),
            objectMapper.createObjectNode().put("query", control),
            objectMapper.createObjectNode().put("query", query).put("url", "附件"))) {
            assertThat(
                agentService.invoke("token", UUID.randomUUID().toString(), code, invalid).path("status").asText())
                .isEqualTo("REJECTED");
        }
        ObjectNode input = objectMapper.createObjectNode();
        input.putObject("image").put("entry", query);
        JsonNode preview = agentService.invoke("token", "one", code, input);
        assertThat(preview.path("status").asText()).isEqualTo("PENDING_CONFIRMATION");
        assertThat(agentService.invoke("token", "two", code, objectMapper.createObjectNode().put("query", query)))
            .isEqualTo(preview);
        verify(agentCommandExecutor).execute(eq(owner), eq(command), eq(query), anyString());
        when(entries.pendingCommand(key)).thenReturn(Optional.of(code));
        assertThat(groupSession("confirm", control).path("status").asText()).isEqualTo("SUCCESS");
        assertThat(groupSession("confirm", control).path("status").asText()).isEqualTo("DUPLICATE");
        verify(agentCommandExecutor).execute(eq(owner), eq(command), eq(control), anyString());
        verifyNoInteractions(rewards, permissions);
    }

    /** 新增查询沿用原只读命令的预算与事件回执。 */
    @ParameterizedTest
    @ValueSource(strings = {"descents", "weekly-rewards", "acrithis", "natahgasa", "weapon-vendors", "circuit",
        "archon-hunts", "sorties", "invasions", "alerts", "void-trader", "fissures", "steel-fissures", "void-storms"})
    void billsWorldQueriesLikeOtherReadCommands(String commandCode) {
        when(command.readOnly()).thenReturn(true);
        for (String id : List.of("a", "b"))
            agentService.invoke("token", id, commandCode, objectMapper.createObjectNode());
        verify(agentCommandExecutor).command(commandCode);
        verify(agentCommandExecutor).execute(eq(owner), eq(command), isNull(), startsWith("tool:"));
        assertThat(turn.remainingQueryBudget).isEqualTo(13);
    }

    /** 仲裁概览和节点筛选走同一只读命令。两种查询各结算一次，只有原插件解释任务和地点。 */
    @Test
    void exposesOptionalArbitrationFiltersAndDeduplicatesEachQuery() {
        when(command.readOnly()).thenReturn(true);
        when(command.configuration()).thenReturn(CommandExecutionConfigurationDTO.defaults());
        when(agentCommandExecutor.actor(context)).thenReturn(owner);
        JsonNode arbitration = objectMapper.valueToTree(agentService.listTools("token").stream()
            .filter(tool -> "arbitration".equals(tool.get("name"))).findFirst().orElseThrow());
        assertThat(arbitration.at("/inputSchema/properties/query/type").asText()).isEqualTo("string");
        assertThat(arbitration.at("/inputSchema/required").size()).isZero();
        assertThat(arbitration.path("description").asText()).contains("生息", "中位数");
        ObjectNode filters = objectMapper.createObjectNode().put("query", "木星 中断");
        assertThat(agentService.invoke("token", "invalid", "arbitration", filters.deepCopy().put("senderId", "other"))
            .path("status").asText()).isEqualTo("REJECTED");
        for (String id : List.of("first", "repeat")) {
            agentService.invoke("token", id, "arbitration", objectMapper.createObjectNode());
            agentService.invoke("token", "filtered-" + id, "arbitration", filters);
        }
        verify(agentCommandExecutor).execute(eq(owner), eq(command), eq(""), startsWith("tool:"));
        verify(agentCommandExecutor).execute(eq(owner), eq(command), eq("木星 中断"), startsWith("tool:"));
        assertThat(turn.remainingQueryBudget).isEqualTo(6);
    }

    /** 带参工具只允许原命令参数，不能用额外字段指定身份或替换插件。 */
    @ParameterizedTest
    @ValueSource(strings = {"forum-loadout", "gold-trash", "silver-trash", "market-batch-price", "market-lich",
        "market-riven", "market-trend", "relics", "riven-analyse", "riven-price-trend", "riven-splice", "translation",
        "warframe-ranking"})
    void forwardsOnlyValidatedArguments(String name) {
        when(command.readOnly()).thenReturn(true);
        ObjectNode args = objectMapper.createObjectNode().put("query", " 冰淞 ");
        assertThat(
            agentService.invoke("token", "a", name, args.deepCopy().put("senderId", "other")).path("status").asText())
            .isEqualTo("REJECTED");
        assertThat(agentService.invoke("token", "role", name, args.deepCopy().put("groupRole", "owner")).path("status")
            .asText()).isEqualTo("REJECTED");
        agentService.invoke("token", "b", name, args);
        agentService.invoke("token", "c", name, args.put("query", "冰淞"));
        verify(agentCommandExecutor).execute(eq(owner), eq(command), eq("冰淞"), startsWith("tool:"));
        assertThat(turn.remainingQueryBudget).isEqualTo(13);
    }

    /** 识图只接受有界业务字段。非法参数在执行业务前拒绝。 */
    @Test
    void validatesCardFieldsBeforeExecutingCommand() throws Exception {
        when(command.readOnly()).thenReturn(true);
        ObjectNode args = (ObjectNode)objectMapper.readTree("""
            {"image":{"weapon":"测试武器","rank":8,"mastery":10,"attributes":[
                {"name":"暴击伤害","value":"+117%"},{"name":"冲击伤害","value":"-90.6%"}]}}
            """);
        agentService.invoke("token", "card", "riven-analyse", args);
        verify(agentCommandExecutor).execute(eq(owner), eq(command), eq("测试武器 +117% 暴击伤害 -90.6% 冲击伤害 等级 8 段位 10"),
            startsWith("tool:"));
        for (ObjectNode invalid : List.of(args.deepCopy().put("query", "另一个"),
            args.deepCopy().put("image", "https://example.org"), args.deepCopy().put("image", "base64"))) {
            assertThat(agentService.invoke("token", UUID.randomUUID().toString(), "riven-analyse", invalid)
                .path("status").asText()).isEqualTo("REJECTED");
        }
        verify(agentCommandExecutor).command("riven-analyse");
    }

    /** 批量查价的奖励选择图保留重复格子和互斥语义。 */
    @Test
    void passesRewardSelectionAsScreenshot() throws Exception {
        when(command.readOnly()).thenReturn(true);
        JsonNode args = objectMapper.readTree("""
            {"image":{"items":["商品甲","商品甲"],"rewardSelection":true}}
            """);
        agentService.invoke("token", "items", "market-batch-price", args);
        verify(agentCommandExecutor).execute(eq(owner), eq(command), eq(
            new WarframeMarketBatchPriceQuery(List.of(), new WarframeMarketScreenshotDTO(List.of("商品甲", "商品甲"), true))),
            startsWith("tool:"));
    }

    /** 武器对比仅接受两侧名称，拒绝被悄悄忽略的翻页参数。 */
    @Test
    void comparesWeaponsWithExplicitType() {
        when(command.readOnly()).thenReturn(true);
        ObjectNode args = objectMapper.createObjectNode().put("keyword", "甲").put("type", "COMPARE_WEAPONS");
        assertThat(agentService.invoke("token", "missing", "catalog", args).path("status").asText())
            .isEqualTo("REJECTED");
        agentService.invoke("token", "pair", "catalog", args.put("other", "乙"));
        verify(agentCommandExecutor).execute(eq(owner), eq(command),
            eq(new WarframeCatalogQuery("甲", 1, WarframeCatalogSection.COMPARE_WEAPONS, null, "乙")),
            startsWith("tool:"));
        assertThat(agentService.invoke("token", "page", "catalog", args.put("page", 2)).path("status").asText())
            .isEqualTo("REJECTED");
    }

    /** 资料视图独立授权，默认参数写法不同也不能重复结算。 */
    @Test
    void usesCatalogPolicyForTypedCatalogViews() {
        ObjectNode args = objectMapper.createObjectNode().put("keyword", "冰淞");
        agentService.invoke("token", "a", "catalog", args.put("type", "GET_MOD"));
        verify(agentCommandExecutor, never()).execute(any(), any(), any(), anyString());
        when(command.readOnly()).thenReturn(true);
        agentService.invoke("token", "b", "catalog", args.put("type", "GET_WEAPON"));
        agentService.invoke("token", "c", "catalog", args.put("type", "GET_WEAPON").put("page", 1));
        assertThat(agentService.invoke("token", "d", "catalog", args.put("type", "GET_WEAPON").put("rank", 2))
            .path("status").asText()).isEqualTo("REJECTED");
        verify(agentCommandExecutor, times(2)).command("catalog");
        verify(agentCommandExecutor).execute(eq(owner), eq(command),
            eq(new WarframeCatalogQuery("冰淞", 1, WarframeCatalogSection.GET_WEAPON, null, null)), startsWith("tool:"));
        assertThat(turn.remainingQueryBudget).isEqualTo(13);
    }

    /** 别名和掉落均使用资料命令的权限，同轮重复请求只执行一次。 */
    @ParameterizedTest
    @EnumSource(value = WarframeCatalogSection.class, mode = EnumSource.Mode.EXCLUDE, names = "COMPARE_WEAPONS")
    void resolvesNameOnceThroughCatalogCommand(WarframeCatalogSection section) {
        when(command.readOnly()).thenReturn(true);
        ObjectNode args = objectMapper.createObjectNode().put("keyword", "刀哥");
        agentService.invoke("token", "a", "catalog", args.put("type", section.name()));
        agentService.invoke("token", "b", "catalog", args.put("page", 1));
        verify(agentCommandExecutor).command("catalog");
        verify(agentCommandExecutor).execute(eq(owner), eq(command),
            eq(new WarframeCatalogQuery("刀哥", 1, section, null, null)), startsWith("tool:"));
        assertThat(turn.remainingQueryBudget).isEqualTo(13);
    }

    /** 工具分组不互相放行。切换资料开关不影响页面查询。 */
    @Test
    void separatesCatalogAndWiki() {
        when(command.readOnly()).thenReturn(true);
        agentProperties.getTools().setCatalog(false);
        ObjectNode args = objectMapper.createObjectNode().put("keyword", "刀哥");
        assertThat(agentService.invoke("token", "a", "catalog", args.deepCopy().put("type", "RESOLVE_ENTITY"))
            .path("status").asText()).isEqualTo("REJECTED");
        agentService.invoke("token", "b", "wiki", args);
        verify(agentCommandExecutor).command("wiki");
        verify(agentCommandExecutor, never()).command("catalog");
        verify(agentCommandExecutor).execute(eq(owner), eq(command),
            eq(new WarframeWikiQuery("刀哥", 1, WarframeWikiSection.PAGE_CANDIDATES)), startsWith("tool:"));
        agentProperties.getTools().setWiki(false);
        agentProperties.getTools().setCatalog(true);
        agentService.invoke("token", "c", "catalog", args.put("type", "GET_WEAPON"));
        verify(agentCommandExecutor).command("catalog");
    }

    /** 群上下文已获准，保留真实的命令输入转换、插件解析和 MCP 结果序列化。 */
    private AgentCommandExecutor createPluginExecutor(CommandDispatcher commandDispatcher) {
        AgentCommandExecutor executor = spy(new AgentCommandExecutor());
        GroupCommandCoordinator coordinator = mock(GroupCommandCoordinator.class);
        ReflectionTestUtils.setField(executor, "objectMapper", objectMapper);
        ReflectionTestUtils.setField(executor, "groupCommandCoordinator", coordinator);
        ReflectionTestUtils.setField(executor, "commandDispatcher", commandDispatcher);
        doReturn(owner).when(executor).actor(any());
        when(coordinator.prepare(any())).thenAnswer(call -> Optional.of(call.getArgument(0)));
        when(commandDispatcher.executeTool(any(), any())).thenAnswer(call -> {
            CommandCall<?> invocation = call.getArgument(0);
            return PreparedCommand.prepare(invocation).execute();
        });
        return executor;
    }

    /** 从真实仲裁命令筛选目标节点，验证模型能读到精华分位数及样本量，不会拿到其他节点的数据。 */
    @Test
    void returnsOnlyMatchingArbitrationNodeAndItsHourlyStatistics() {
        WarframeArbitrationService arbitrationService = mock(WarframeArbitrationService.class);
        ArbitrationPlugin plugin = new ArbitrationPlugin();
        ReflectionTestUtils.setField(plugin, "warframeArbitrationService", arbitrationService);
        Instant now = Instant.parse("2026-12-19T00:00:00Z");
        ArbitrationScheduleEntryDTO other = new ArbitrationScheduleEntryDTO("a", now, now.plusSeconds(3600), "Kappa",
            "中断", "Grineer", "赛德娜", "{}", "SolNode177", 630, 710, 42, "C");
        ArbitrationScheduleEntryDTO target = new ArbitrationScheduleEntryDTO("b", now.plusSeconds(3600),
            now.plusSeconds(7200), "Ganymede", "中断", "Corpus", "木星", "{}", "SolNode87", 803, 867, 29, "A");
        when(arbitrationService.query(QueryType.COMMAND_TIMELINE)).thenReturn(
            new ArbitrationScheduleDTO(List.of(other, target), "", now, ZoneId.of("Asia/Shanghai"), now, true));
        when(command.descriptor().code()).thenReturn("arbitration");
        when(command.descriptor().name()).thenReturn("仲裁");
        doReturn(plugin).when(command).plugin();
        AgentCommandExecutor executor = createPluginExecutor(mock(CommandDispatcher.class));
        JsonNode items = executor.execute(owner, command, "木星 中断", "filtered").at("/blocks/0/data/items");
        assertThat(items.size()).isOne();
        assertThat(items.at("/0/node").asText()).isEqualTo("Ganymede");
        assertThat(items.at("/0/essenceAmount").asInt()).isEqualTo(803);
        assertThat(items.at("/0/upperQuartileAmount").asInt()).isEqualTo(867);
        assertThat(items.at("/0/sampleCount").asInt()).isEqualTo(29);
        assertThat(items.at("/0/efficiencyGrade").asText()).isEqualTo("A");
    }

    /** 两个真实插件分别解析链接和资料，不触发截图或二次匹配。 */
    @Test
    void executesCatalogAndWikiThroughTheirOwnPlugins() {
        WikiPlugin wikiPlugin = new WikiPlugin();
        WarframeWikiSearchService pages = mock(WarframeWikiSearchService.class);
        WarframeCatalogService catalog = mock(WarframeCatalogService.class);
        ReflectionTestUtils.setField(wikiPlugin, "warframeWikiSearchService", pages);
        CatalogPlugin catalogPlugin = new CatalogPlugin();
        ReflectionTestUtils.setField(catalogPlugin, "warframeCatalogService", catalog);
        when(pages.search("冰淞")).thenReturn(List.of(new WarframeWikiPageDTO("冰淞")));
        when(pages.findExactTitles("大蜘蛛")).thenReturn(List.of("利润收割者圆蛛"));
        when(pages.findExactTitles("重名")).thenReturn(List.of("A", "B", "C", "D", "E", "F"));
        WarframeCatalogQuery query = new WarframeCatalogQuery("冰淞", 1, WarframeCatalogSection.SEARCH_ITEMS, null, null);
        doReturn(PageResult.slice(List.of(new NameVO("武器", "冰淞", "Verglas")), 1, 6)).when(catalog).lookup(query);
        CommandDescriptor descriptor = mock(CommandDescriptor.class);
        when(descriptor.code()).thenReturn("wiki");
        when(descriptor.name()).thenReturn("Wiki");
        when(command.descriptor()).thenReturn(descriptor);
        doReturn(wikiPlugin).when(command).plugin();
        CommandDispatcher dispatcher = mock(CommandDispatcher.class);
        AgentCommandExecutor executor = createPluginExecutor(dispatcher);
        assertThat(executor.execute(owner, command, "冰淞", "a").at("/blocks/0/links/0/href").asText())
            .startsWith("https://warframe.huijiwiki.com/wiki/");
        JsonNode exact =
            executor.execute(owner, command, new WarframeWikiQuery("大蜘蛛", 1, WarframeWikiSection.PAGE_CANDIDATES), "d")
                .at("/blocks/0/data/records/0");
        assertThat(exact.path("exact").asBoolean()).isTrue();
        assertThat(exact.path("ambiguous").isBoolean()).isTrue();
        assertThat(exact.path("ambiguous").asBoolean()).isFalse();
        assertThat(exact.path("title").asText()).isEqualTo("利润收割者圆蛛");
        assertThat(exact.path("href").asText()).startsWith("https://warframe.huijiwiki.com/wiki/");
        JsonNode suggestion =
            executor.execute(owner, command, new WarframeWikiQuery("冰淞", 1, WarframeWikiSection.PAGE_CANDIDATES), "e")
                .at("/blocks/0/data/records/0");
        assertThat(suggestion.path("exact").isBoolean()).isTrue();
        assertThat(suggestion.path("exact").asBoolean()).isFalse();
        JsonNode last =
            executor.execute(owner, command, new WarframeWikiQuery("重名", 2, WarframeWikiSection.PAGE_CANDIDATES), "f")
                .at("/blocks/0/data");
        assertThat(last.path("total").asInt()).isEqualTo(6);
        assertThat(last.at("/records/0/ambiguous").asBoolean()).isTrue();
        WarframeWikiQuery unknown = new WarframeWikiQuery("未知简称", 1, WarframeWikiSection.PAGE_CANDIDATES);
        assertThat(executor.execute(owner, command, unknown, "miss").path("reason").asText())
            .isEqualTo("ENTITY_NAME_NOT_MATCHED");
        when(descriptor.code()).thenReturn("catalog");
        when(descriptor.name()).thenReturn("资料");
        doReturn(catalogPlugin).when(command).plugin();
        assertThat(executor.execute(owner, command, query, "b").at("/blocks/0/data/records/0/english").asText())
            .isEqualTo("Verglas");
        for (WarframeCatalogSection section : List.of(WarframeCatalogSection.RESOLVE_ENTITY,
            WarframeCatalogSection.GET_ARCANE)) {
            WarframeCatalogQuery miss = new WarframeCatalogQuery("未知简称", 1, section, null, null);
            doReturn(PageResult.slice(List.of(), 1, 6)).when(catalog).lookup(miss);
            JsonNode unmatched = executor.execute(owner, command, miss, section.name());
            assertThat(unmatched.path("status").asText()).isEqualTo("REJECTED");
            assertThat(unmatched.path("reason").asText()).isEqualTo("ENTITY_NAME_NOT_MATCHED");
        }
        verify(dispatcher, times(8)).executeTool(any(), any());
    }

    /** 商品名称未命中才能尝试换称呼，明确商品的空订单不得触发重新选品。 */
    @Test
    void distinguishesMarketNameMissFromEmptyOrders() {
        MarketPlugin marketPlugin = new MarketPlugin();
        WarframeMarketService warframeMarketService = mock(WarframeMarketService.class);
        ReflectionTestUtils.setField(marketPlugin, "warframeMarketItemMatcher", mock(WarframeMarketItemMatcher.class));
        ReflectionTestUtils.setField(marketPlugin, "warframeMarketService", warframeMarketService);
        CommandDescriptor descriptor = mock(CommandDescriptor.class);
        when(descriptor.code()).thenReturn("market");
        when(descriptor.name()).thenReturn("市场");
        when(command.descriptor()).thenReturn(descriptor);
        doReturn(marketPlugin).when(command).plugin();
        AgentCommandExecutor executor = createPluginExecutor(mock(CommandDispatcher.class));
        WarframeMarketCommandDTO unknown = new WarframeMarketCommandDTO("未知简称", "pc", OrderFilter.ALL, false, 1, null);
        assertThat(executor.execute(owner, command, unknown, "miss").path("reason").asText())
            .isEqualTo("ENTITY_NAME_NOT_MATCHED");
        when(warframeMarketService.queryOrders(any())).thenReturn(Optional.of(mock(WarframeMarketOrderPageDTO.class)));
        WarframeMarketCommandDTO explicit =
            new WarframeMarketCommandDTO("test_set", "pc", OrderFilter.ALL, false, 1, null);
        JsonNode empty = executor.execute(owner, command, explicit, "empty");
        assertThat(empty.has("reason")).isFalse();
        assertThat(empty.path("message").asText()).contains("没有订单");
        verify(warframeMarketService).queryOrders(any());
    }

    /** 模拟已认证的群消息入口。 */
    private JsonNode groupSession(String messageId, String control) {
        return agentService
            .openSession(new AgentSessionDTO(null, BotPlatform.ONEBOT, "123", "u", "g", messageId, null, control));
    }

    /** 专用核验可以免费核对术语。改价、撤权或直接调用其他工具都不能消耗额外积分。 */
    @Test
    void limitsReviewLookupsToFreeAuthorizedReferences() {
        turn.reviewing = true;
        when(agentCommandExecutor.actor(context)).thenReturn(owner);
        when(command.configuration()).thenReturn(CommandExecutionConfigurationDTO.defaults());
        when(command.readOnly()).thenReturn(true);
        ObjectNode keyword = objectMapper.createObjectNode().put("keyword", "术语");
        ObjectNode query = objectMapper.createObjectNode().put("query", "词条");
        assertThat(agentService.listTools("token")).extracting(tool -> tool.get("name")).doesNotContain("catalog",
            "translation");
        assertThat(agentService.invoke("token", "paid", "catalog", keyword.put("type", "RESOLVE_ENTITY")).path("status")
            .asText()).isEqualTo("REJECTED");
        when(agentCommandExecutor.configuredCostPoints(command)).thenReturn(0L);
        assertThat(agentService.listTools("token")).extracting(tool -> tool.get("name"))
            .contains("catalog", "translation").doesNotContain("market", "get-weapon");
        assertThat(
            agentService.invoke("token", "name", "catalog", keyword.put("type", "RESOLVE_ENTITY").put("keyword", "别名"))
                .path("status").asText())
            .isEqualTo("SUCCESS");
        assertThat(agentService.invoke("token", "translate", "translation", query).path("status").asText())
            .isEqualTo("SUCCESS");
        when(agentCommandExecutor.checkAccess(owner, command)).thenReturn(CommandAccessDecision.denied("已撤权"));
        assertThat(
            agentService.invoke("token", "revoked", "translation", query.put("query", "其他词条")).path("status").asText())
            .isEqualTo("REJECTED");
        assertThat(agentService.invoke("token", "outside", "catalog", keyword.put("type", "GET_WEAPON")).path("status")
            .asText()).isEqualTo("REJECTED");
        assertThat(turn.remainingQueryBudget).isEqualTo(20);
        verify(agentCommandExecutor, times(2)).execute(eq(owner), eq(command), any(), anyString());
    }

    /** 网页票据、普通群轮次、未查证家族及中途撤权均不能直接发起市场写操作。 */
    @Test
    void restrictsMarketReviewToAuthorizedGroupAndObservedFamily() throws Exception {
        String upload = "riven-market-upload";
        when(command.configuration()).thenReturn(CommandExecutionConfigurationDTO.defaults());
        when(agentCommandExecutor.actor(any())).thenReturn(owner);
        WarframeRivenReviewService reviews = mock(WarframeRivenReviewService.class);
        ReflectionTestUtils.setField(agentService, "warframeRivenReviewService", reviews);
        when(reviews.catalog()).thenReturn(
            Map.of("fulmin", new FamilyDTO(List.of("雷霆"), "rifle"), "thalys", new FamilyDTO(List.of("大力士"), "melee")));
        when(reviews.basis("fulmin")).thenReturn(new WarframeRivenReviewBasisDTO("fulmin", "2026-12-28", "", null,
            Map.of(), Map.of(), List.of("viral"), null));
        ObjectNode input = (ObjectNode)objectMapper.readTree("""
            {"weapon":"fulmin","positive":["a","b","c","d","e"],"negative":["f","g","h","i"],
            "reason":"攻略明确推荐且当轮有多个卖家支持","sources":["https://a.org"],
            "previous":"","operation":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","round":"2026-12-28"}
            """);
        assertThat(agentService.invoke("token", "write", upload, input).path("status").asText()).isEqualTo("REJECTED");
        AgentSessionDTO ticket =
            new AgentSessionDTO(UUID.randomUUID(), null, null, null, null, null, null, "riven-review");
        assertThat(agentService.openSession(ticket).has("token")).isFalse();
        AgentSessionDTO session =
            new AgentSessionDTO(null, BotPlatform.ONEBOT, "123", "u", "g", "m", "owner", "riven-review");
        RuntimeCommand read = mock(RuntimeCommand.class);
        when(read.configuration()).thenReturn(CommandExecutionConfigurationDTO.defaults());
        when(read.readOnly()).thenReturn(true);
        when(agentCommandExecutor.command("riven-splice")).thenReturn(read);
        String token = agentService.openSession(session).path("token").asText();
        assertThat(agentService.invoke(token, "early", upload, input).path("status").asText()).isEqualTo("REJECTED");
        assertThat(agentService.invoke(token, "outside", "market", input).path("status").asText())
            .isEqualTo("REJECTED");
        when(agentCommandExecutor.execute(eq(owner), eq(read), eq("雷霆"), anyString()))
            .thenReturn((ObjectNode)objectMapper.readTree("""
                {"status":"SUCCESS","blocks":[{"data":{"references":{"guidance":{"weapon":"fulmin"}}}}]}
                """));
        assertThat(
            agentService.invoke(token, "read", "riven-splice", objectMapper.createObjectNode().put("query", "雷霆"))
                .at("/review/slug").asText())
            .isEqualTo("fulmin");
        when(command.readOnly()).thenReturn(false);
        assertThat(agentService.invoke(token, "write", upload, input).path("status").asText()).isEqualTo("SUCCESS");
        AgentSessionDTO next =
            new AgentSessionDTO(null, BotPlatform.ONEBOT, "123", "u", "g", "m", "owner", "riven-review " + token);
        assertThat(groupSession("other", next.control()).has("token")).isFalse();
        String renewed = agentService.openSession(next).path("token").asText();
        assertThat(renewed).isNotBlank();
        assertThat(agentService.openSession(next).has("token")).isFalse();
        assertThat(agentService.invoke(renewed, "early", upload, input).path("status").asText()).isEqualTo("REJECTED");
        assertThat(
            agentService.invoke(renewed, "read", "riven-splice", objectMapper.createObjectNode().put("query", "雷霆"))
                .at("/review/slug").asText())
            .isEqualTo("fulmin");
        when(agentCommandExecutor.checkAccess(any(), any())).thenReturn(CommandAccessDecision.denied("已撤权"));
        input.put("operation", "b".repeat(32));
        assertThat(agentService.invoke(renewed, "again", upload, input).path("status").asText()).isEqualTo("REJECTED");
        verify(agentCommandExecutor, times(1)).execute(eq(owner), eq(command), isA(WarframeRivenReviewDTO.class),
            anyString());
    }

    /** 真实权限策略要求同时满足系统角色和消息角色，QQ 官方按已绑定账号检查。 */
    @Test
    void enforcesBothRolesForBothGroupAdaptersOnMarketUpload() {
        DatabaseCommandAccessPolicy policy = new DatabaseCommandAccessPolicy();
        BotGroupCommandContextResolver groups = mock(BotGroupCommandContextResolver.class);
        BotGroupMemberIdentityResolver members = mock(BotGroupMemberIdentityResolver.class);
        SysUserRepository users = mock(SysUserRepository.class);
        ReflectionTestUtils.setField(policy, "commandRegistry", mock(CommandRegistry.class));
        ReflectionTestUtils.setField(policy, "botGroupCommandContextResolver", groups);
        ReflectionTestUtils.setField(policy, "botGroupMemberIdentityResolver", members);
        ReflectionTestUtils.setField(policy, "sysUserRepository", users);
        BotGroup group = new BotGroup();
        group.setId(1L);
        BotGroupMember member = new BotGroupMember();
        member.setEnabled(true);
        member.setQqId("101");
        member.setMemberOpenid("open");
        member.setQqBoundAt(LocalDateTime.now());
        when(groups.resolve(any())).thenReturn(Optional.of(new BotGroupCommandContext(group, null)));
        when(members.findByPlatformIdentity(eq(1L), any(), anyString())).thenReturn(Optional.of(member));
        SysRole role = new SysRole();
        role.setId(2L);
        SysUser user = new SysUser();
        user.getRoles().add(role);
        when(users.findWithRolesByQqNumber("101")).thenReturn(Optional.of(user));
        CommandDescriptor descriptor = mock(CommandDescriptor.class);
        when(descriptor.code()).thenReturn("riven-market-upload");
        CommandPolicyDTO required =
            new CommandPolicyDTO(true, false, Set.of(), Set.of(2L), "OWNER", true, CommandCostConfigurationDTO.free());
        CommandExecutionConfigurationDTO config =
            new CommandExecutionConfigurationDTO(true, List.of(), "", 0, false, false, required);
        for (BotPlatform platform : List.of(BotPlatform.ONEBOT, BotPlatform.QQ_OFFICIAL)) {
            String sender = platform == BotPlatform.ONEBOT ? "101" : "open";
            BotMessageContext groupMessage =
                BotMessageContext.of(platform, BotMessageScope.GROUP, "123", sender, "g", "msg", "", "", null);
            BotMessageContext ownerMessage =
                groupMessage.withGroupSender(SenderGroupRole.OWNER, null).forMcpCommand("call", descriptor.code());
            role.setEnabled(false);
            assertThat(policy.check(ownerMessage, descriptor, config).allowed()).isFalse();
            role.setEnabled(true);
            assertThat(policy.check(ownerMessage, descriptor, config).allowed()).isTrue();
            BotMessageContext admin =
                groupMessage.withGroupSender(SenderGroupRole.ADMIN, null).forMcpCommand("admin", descriptor.code());
            assertThat(policy.check(admin, descriptor, config).allowed()).isFalse();
        }
    }
}
