package com.nnm.bot.mcp.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.channel.runtime.ClusterBotRuntime;
import com.nnm.bot.core.messaging.constant.BotMessageScope;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.messaging.service.impl.MessageInputServiceImpl;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.mcp.config.AgentProperties;
import com.nnm.bot.mcp.constant.AgentTool;
import com.nnm.bot.mcp.controller.AgentMcpController;
import com.nnm.bot.mcp.pojo.dto.AgentSessionDTO;
import com.nnm.bot.mcp.service.AgentService;
import com.nnm.bot.mcp.service.impl.AgentCommandExecutor.Actor;
import com.nnm.bot.warframe.plugin.runtime.market.MarketBatchPricePlugin;
import com.nnm.bot.warframe.plugin.runtime.riven.RivenAnalysePlugin;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketBatchPriceService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

/** 覆盖委托隔离、并发重放、过期与工具协议边界。 */
class AgentTurnTest {
    private final ObjectMapper mapper = new ObjectMapper();

    /** 同一消息查两件物品可分别执行，重复回调不再调用插件。 */
    @Test
    void serializesRetriesAndRejectsReuseWithChangedArguments() {
        AgentTurn turn = new AgentTurn(null, "test-request", Instant.now().plusSeconds(30), 2, 10);
        AtomicInteger calls = new AtomicInteger();
        ObjectNode first = mapper.createObjectNode().put("itemInput", "充沛");
        ObjectNode second = mapper.createObjectNode().put("itemInput", "保卫者");
        IntStream.range(0, 20).parallel()
            .forEach(index -> assertThat(
                turn.once("a", "market", first, true, () -> mapper.createObjectNode().put("n", calls.incrementAndGet()))
                    .path("n").asInt())
                .isOne());
        assertThat(
            turn.once("b", "market", second, true, () -> mapper.createObjectNode().put("n", calls.incrementAndGet()))
                .path("n").asInt())
            .isEqualTo(2);
        assertThatThrownBy(() -> turn.once("a", "market", second, true, mapper::createObjectNode))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> turn.once("c", "market", first, true, mapper::createObjectNode))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AgentTurn(null, "test-request", Instant.EPOCH, 2, 10).once("a", "market", first,
            true, mapper::createObjectNode)).isInstanceOf(IllegalArgumentException.class);
    }

    /** 两项任务必须同时进入，第三项及写操作不能并发进入，同参的另一编号共享在途结果。 */
    @Test
    void sharesInFlightReceiptsAndBoundsParallelReads() throws Exception {
        AgentTurn turn = new AgentTurn(null, "parallel", Instant.now().plusSeconds(30), 6, 10);
        CountDownLatch entered = new CountDownLatch(2);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger executing = new AtomicInteger();
        AtomicInteger calls = new AtomicInteger();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<ObjectNode>> reads = IntStream.range(0, 4)
                .mapToObj(index -> executor.submit(() -> turn.once("id-" + index, "market", index % 3, true, () -> {
                    calls.incrementAndGet();
                    assertThat(executing.incrementAndGet()).isLessThanOrEqualTo(2);
                    entered.countDown();
                    try {
                        assertThat(release.await(5, TimeUnit.SECONDS)).isTrue();
                    } catch (InterruptedException interrupted) {
                        throw new AssertionError(interrupted);
                    } finally {
                        executing.decrementAndGet();
                    }
                    return mapper.createObjectNode().put("reserved", turn.reserveBudget(AgentTool.MARKET, 6));
                }))).toList();
            try {
                assertThat(entered.await(3, TimeUnit.SECONDS)).isTrue();
                assertThat(calls.get()).isEqualTo(2);
            } finally {
                release.countDown();
            }
            Future<ObjectNode> write = executor.submit(() -> turn.once("write", "subscribe", "a", false, () -> {
                assertThat(executing.get()).isZero();
                return mapper.createObjectNode();
            }));
            assertThat(reads.getFirst().get()).isSameAs(reads.getLast().get());
            int reserved = 0;
            for (Future<ObjectNode> future : reads.subList(0, 3))
                if (future.get().path("reserved").asBoolean())
                    reserved++;
            write.get();
            assertThat(reserved).isOne();
            assertThat(calls.get()).isEqualTo(3);
            assertThat(turn.remainingQueryBudget).isEqualTo(4);
        }
    }

    /** 真实图片命令在 MCP 只解析参数，即使 Java 没有这个群入口的连接也不读渠道或调用 OCR。 */
    @Test
    void parsesRivenAndBatchPriceTextWithoutBotConnection() {
        BotMessageContext source =
            BotMessageContext.of(BotPlatform.ONEBOT, BotMessageScope.GROUP, "bot", "u", "group", "id", "", "", null);
        ClusterBotRuntime clusterBotRuntime = mock(ClusterBotRuntime.class);
        MessageInputServiceImpl messageInputService = new MessageInputServiceImpl();
        ReflectionTestUtils.setField(messageInputService, "clusterBotRuntime", clusterBotRuntime);
        RivenAnalysePlugin rivenAnalysePlugin = new RivenAnalysePlugin();
        MarketBatchPricePlugin marketBatchPricePlugin = new MarketBatchPricePlugin();
        ReflectionTestUtils.setField(rivenAnalysePlugin, "messageInputService", messageInputService);
        ReflectionTestUtils.setField(marketBatchPricePlugin, "messageInputService", messageInputService);
        WarframeMarketBatchPriceService warframeMarketBatchPriceService = mock(WarframeMarketBatchPriceService.class);
        ReflectionTestUtils.setField(marketBatchPricePlugin, "warframeMarketBatchPriceService",
            warframeMarketBatchPriceService);

        String rivenCode = AgentTool.RIVEN_ANALYSE.commandCode();
        String card = "伯斯顿 +99.7% 多重射击 +105.2% 火焰伤害";
        CommandInvocation riven = new CommandInvocation(source.forMcpCommand("a", rivenCode), rivenCode, "紫卡分析", card);
        assertThat(rivenAnalysePlugin.parse(riven).text()).isEqualTo(card);
        String batchCode = AgentTool.MARKET_BATCH_PRICE.commandCode();
        CommandInvocation batch =
            new CommandInvocation(source.forMcpCommand("b", batchCode), batchCode, "查价", "传说核心，Saryn Prime 蓝图");
        assertThat(marketBatchPricePlugin.parse(batch).names()).containsExactly("传说核心", "Saryn Prime 蓝图");
        verifyNoInteractions(clusterBotRuntime, warframeMarketBatchPriceService);
    }

    /** 群或成员变化后不能使用另一个人的确认。 */
    @Test
    void requiresSameActor() {
        BotMessageContext source =
            BotMessageContext.of(BotPlatform.ONEBOT, BotMessageScope.GROUP, "bot", "u", "group", "id", "", "", null);
        Actor owner = new Actor(source, 1, 2L, "123");
        assertThat(owner.owns(new Actor(source, 1, 3L, "123"))).isFalse();
        assertThat(owner.owns(new Actor(source, 2, 2L, "123"))).isFalse();
        assertThat(owner.owns(owner)).isTrue();
    }

    /** 令牌和来源校验在解析工具参数之前执行。 */
    @Test
    void protectsToolEndpoint() throws Exception {
        AgentMcpController controller = new AgentMcpController();
        AgentService service = mock(AgentService.class);
        ReflectionTestUtils.setField(controller, "objectMapper", mapper);
        ReflectionTestUtils.setField(controller, "agentService", service);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        assertThat(controller.post(request).getStatusCode().value()).isEqualTo(403);
        request.addHeader("Authorization", "Bearer tmp");
        assertThat(controller.post(request).getStatusCode().value()).isEqualTo(401);
        when(service.active("tmp")).thenReturn(true);
        when(service.listTools("tmp")).thenReturn(List.of(Map.of("name", "subscribe"), Map.of("name", "market")));
        request.setContent(mapper.writeValueAsBytes(
            mapper.createObjectNode().put("jsonrpc", "2.0").put("method", "tools/list").put("id", 1)));
        assertThat(controller.post(request).getBody()).contains("subscribe", "market").doesNotContain("nnm-agent",
            "fissures");
        request.addHeader("Origin", "http://localhost");
        assertThat(controller.post(request).getStatusCode().value()).isEqualTo(403);
    }

    /** 外部来源和普通工具会话无权申请其他成员的身份。 */
    @Test
    void requiresLocalServiceCredentialForSession() throws Exception {
        AgentMcpController controller = new AgentMcpController();
        AgentProperties properties = new AgentProperties();
        properties.setSecret("x".repeat(32));
        AgentService service = mock(AgentService.class);
        ReflectionTestUtils.setField(controller, "agentProperties", properties);
        ReflectionTestUtils.setField(controller, "objectMapper", mapper);
        ReflectionTestUtils.setField(controller, "agentService", service);
        MockHttpServletRequest request = new MockHttpServletRequest();
        AgentSessionDTO session = new AgentSessionDTO(null, BotPlatform.QQ_OFFICIAL, "123", "u", "g", "m", null, null);
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("Authorization", "Bearer turn-only");
        assertThat(controller.open(request, session).getStatusCode().value()).isEqualTo(403);
        request.removeHeader("Authorization");
        request.addHeader("Authorization", "Bearer " + properties.getSecret());
        request.setRemoteAddr("192.0.2.1");
        assertThat(controller.open(request, session).getStatusCode().value()).isEqualTo(403);
        verifyNoInteractions(service);
        request.setRemoteAddr("127.0.0.1");
        when(service.openSession(session)).thenReturn(mapper.createObjectNode().put("token", "turn-only"));
        assertThat(controller.open(request, session).getBody()).contains("turn-only");
    }

    /** 启停不依赖模型，确保两个缓存均可创建、关闭。 */
    @Test
    void startsWithoutModelCredentials() {
        AgentServiceImpl service = new AgentServiceImpl();
        ReflectionTestUtils.setField(service, "agentProperties", new AgentProperties());
        service.initialize();
        try {
            assertThat(service.issueTicket(1).ticket()).isNull();
        } finally {
            service.close();
        }
    }
}
