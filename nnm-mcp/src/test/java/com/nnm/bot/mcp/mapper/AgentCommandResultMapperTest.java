package com.nnm.bot.mcp.mapper;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.CommandDisplay;
import com.nnm.bot.core.messaging.model.RelatedCommand;
import com.nnm.bot.core.messaging.model.RelatedParameter;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.CommandPresentationConstants.ParameterType;
import com.nnm.bot.mcp.constant.AgentTool;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.watch.WarframeSubscriptionUsageVO;
import com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateDisplayMapper;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.SteelPathBonusVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** 从真实命令 VO 验证 MCP 的数据边界，避免模板字段成为工具的隐式依赖。 */
class AgentCommandResultMapperTest {
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** 续选复用参数及顺序，不将翻页、跨命令导航或写操作当作查询。 */
    @Test
    void interactionReusesReviewedQueryArgumentsInDisplayOrder() {
        ReplyBlock.Text body = new ReplyBlock.Text("请选择");
        ReplyBlock.Navigation choices = new ReplyBlock.Navigation(1,
            List.of(
                RelatedCommand.query("market", "赋能·充沛", CommandDisplay.REQUIRED, "arcane_energize sell 2")
                    .orElseThrow(),
                RelatedCommand.query("market", "充沛射击", CommandDisplay.REQUIRED, "energizing_shot sell 2").orElseThrow(),
                RelatedCommand.query("market", "赋能·充沛", CommandDisplay.REQUIRED, "another sell 2").orElseThrow(),
                RelatedCommand.query("market", "重复", CommandDisplay.REQUIRED, "another sell 2").orElseThrow(),
                RelatedCommand.query("market", "下一页", CommandDisplay.OPTIONAL, "充沛 第2页").orElseThrow(),
                RelatedCommand.query("other", "其他", CommandDisplay.REQUIRED, "other").orElseThrow()));
        CommandResult prompt = CommandResult.interaction(List.of(body, choices));
        ObjectNode output = AgentCommandResultMapper.toolResult(objectMapper, "market", prompt);
        assertThat(output.path("status").asText()).isEqualTo("INTERACTION");
        assertThat(output.path("message").asText()).isEqualTo("请选择");
        assertThat(output.path("choices"))
            .isEqualTo(objectMapper.valueToTree(List.of(Map.of("label", "赋能·充沛", "query", "arcane_energize sell 2"),
                Map.of("label", "充沛射击", "query", "energizing_shot sell 2"),
                Map.of("label", "赋能·充沛", "query", "another sell 2"))));
        assertThat(output.toString()).doesNotContain("重复", "下一页", "其他");
        assertThat(AgentCommandResultMapper.toolResult(objectMapper, "other", prompt).has("choices")).isFalse();
        assertThat(AgentCommandResultMapper.toolResult(objectMapper, "market", CommandResult.text("成功")).has("choices"))
            .isFalse();
    }

    /** 八种可续选命令都传递按钮原值，说明、写入、非查询参数不能混入目录。 */
    @Test
    void onlyReviewedReadToolsForwardTheirOwnQuery() {
        Map<AgentTool,
            String> queries = Map.of(AgentTool.MARKET, "arcane_energize ps4 sell 满级 3", AgentTool.MARKET_TREND,
                "arcane_energize buy 48H", AgentTool.MARKET_BATCH_PRICE, "甲，energizing_shot，乙", AgentTool.MARKET_LICH,
                "kuva_nukor 2", AgentTool.MARKET_RIVEN, "nukor 多重 离线 3", AgentTool.RIVEN_PRICE_TREND, "nukor",
                AgentTool.RIVEN_SPLICE, "nukor 3+1", AgentTool.RELICS, "Mirage Prime 系统 2");
        for (AgentTool tool : AgentTool.values()) {
            String code = tool.getCode();
            String query = queries.getOrDefault(tool, "不可回发");
            RelatedCommand choice = RelatedCommand.query(code, "候选", CommandDisplay.REQUIRED, query).orElseThrow();
            RelatedCommand token = new RelatedCommand(code, "其他入口", CommandDisplay.REQUIRED, List
                .of(new RelatedCommand.Argument(new RelatedParameter("ticket", ParameterType.TOKEN, 16), "internal")));
            CommandResult result = CommandResult
                .interaction(List.of(new ReplyBlock.Text("选择"), new ReplyBlock.Navigation(1, List.of(token, choice))));
            ObjectNode output = AgentCommandResultMapper.toolResult(objectMapper, code, result);
            if (queries.containsKey(tool)) {
                assertThat(tool.publicQuery()).isTrue();
                assertThat(output.at("/choices/0/query").asText()).isEqualTo(query);
                assertThat(output.path("choices").size()).isOne();
            } else
                assertThat(output.has("choices")).as(code).isFalse();
        }
    }

    /** 路线、档位和候选池均可读取，内部标识、模板资源和回调不会穿过协议边界。 */
    @Test
    void tauKeepsRouteAndSiteRewardsWithoutRendering() {
        Map<String, Object> job = Map.of("tier", 1, "node", "甲到乙", "missionType", "生存", "challengeDescription",
            "旋转 1 三眼小丑", "normal", Map.of("standing", 1000), "steelPath", Map.of("standing", 1500));
        Map<String, Object> site = Map.of("name", "甲", "key", "internal-site", "jobs", List.of(job));
        Map<String, Object> pool = Map.of("site", "甲", "name", "据点候选", "rewards",
            List.of(Map.of("displayName", "系统蓝图", "count", 2, "probability", 0.05, "imageUrl", "image-only")));
        JsonNode bounty = firstItem("tau-bounties",
            Map.of("syndicate", "熔城联盟", "seed", 32, "siteBounties", List.of(site), "staticRewardPools", List.of(pool)));
        JsonNode route = bounty.at("/siteBounties/0/jobs/0");
        assertThat(route.path("node").asText()).isEqualTo("甲到乙");
        assertThat(route.path("normalStanding").asInt()).isEqualTo(1000);
        assertThat(route.path("steelPathStanding").asInt()).isEqualTo(1500);
        assertThat(bounty.at("/staticRewardPools/0/site").asText()).isEqualTo("甲");
        assertThat(bounty.at("/staticRewardPools/0/rewards/0/item").asText()).isEqualTo("系统蓝图");
        assertThat(bounty.at("/staticRewardPools/0/rewards/0/probability").asDouble()).isEqualTo(0.05);
    }

    /** 钢铁保底属于整轮，不能和某个据点奖池合并或在没有任务时孤立显示。 */
    @Test
    void keepsGuaranteedBonusSeparateFromSiteCandidates() {
        SteelPathBonusVO bonus = new SteelPathBonusVO("钢铁精华", 1, 1, List.of("甲", "乙"));
        WarframeWorldStateVO state = WarframeWorldStateDisplayMapper.from("tau-bounties",
            Map.of("items", List.of(Map.of("syndicate", "熔城联盟")), "steelPathBonus", bonus));
        JsonNode data = AgentCommandResultMapper
            .toolResult(objectMapper, "test",
                CommandResult.htmlWithTemplate(state, WarframeWorldStateDisplayMapper::templateData))
            .at("/blocks/0/data");
        assertThat(data.at("/steelPathBonus/arcaneCandidates").size()).isEqualTo(2);
        assertThat(data.at("/steelPathBonus/arcaneDrawCount").asInt()).isOne();
        assertThat(data.at("/items/0/steelPathBonus").isMissingNode()).isTrue();
        assertThat(WarframeWorldStateDisplayMapper
            .from("tau-bounties", Map.of("items", List.of(), "steelPathBonus", bonus)).steelPathBonus()).isNull();
    }

    /** 已配对的奖励、营地任务和商人轮换不会因图片重组丢失或错配。 */
    @Test
    void retainsNestedRewardsAndMissionDetails() {
        Map<String, Object> pool = Map.of("name", "候选", "rewards", List.of(Map.of("item", "甲", "chance", 8)));
        JsonNode bounty =
            firstItem("holdfasts", Map.of("supplementalJobs", List.of(Map.of("tier", 2, "candidateRewardPool", pool))));
        assertThat(bounty.at("/supplementalJobs/0/candidateRewardPool/rewards/0/chance").asInt()).isEqualTo(8);
        JsonNode camp =
            firstItem("ostrons", Map.of("campBounties", List.of(Map.of("label", "营地", "missions", List.of("任务一")))));
        assertThat(camp.at("/campBounties/0/missions/0").asText()).isEqualTo("任务一");
        JsonNode invasion = firstItem("invasions", Map.of("attackerFaction", "甲", "defenderFaction", "乙"));
        assertThat(invasion.path("defenderFaction").asText()).isEqualTo("乙");
        JsonNode steel = firstItem("steel-path", Map.of("rotation", List.of(Map.of("price", 20, "item", "甲"))));
        assertThat(steel.at("/rotation/0/price").asText()).isEqualTo("20");
        JsonNode fissure = firstItem("steel-fissures", Map.of("systemName", "地球", "hard", true));
        assertThat(fissure.path("hard").asBoolean()).isTrue();
        assertThat(fissure.path("systemName").asText()).isEqualTo("地球");
    }

    /** 只读列表保留本人规则，确认写操作仅返回标题。 */
    @Test
    void subscriptionListAndConfirmationHaveDifferentScopes() {
        WarframeSubscriptionUsageVO usage = new WarframeSubscriptionUsageVO("订阅成功", "",
            List.of(new WarframeSubscriptionUsageVO.ExampleVO("裂缝", "钢铁", "", false)), List.of(), "", "");
        ObjectNode result = AgentCommandResultMapper.toolResult(objectMapper, "test", CommandResult.html("", usage));
        assertThat(result.at("/blocks/0/data/chatExamples/0/notifyEnabled").isBoolean()).isTrue();
        ObjectNode receipt = AgentCommandResultMapper.confirmation(result);
        assertThat(receipt.path("message").asText()).isEqualTo("订阅成功");
        assertThat(receipt.has("blocks")).isFalse();
    }

    /** 比较模板与工具的公共字段，同时禁止工具提取期间调用模板映射。 */
    private JsonNode firstItem(String command, Map<String, Object> row) {
        WarframeWorldStateVO state = WarframeWorldStateDisplayMapper.from(command,
            Map.of("items", List.of(row), "headerImageUrl", "image-only"));
        CommandResult result = CommandResult.htmlWithTemplate(state, ignored -> {
            throw new AssertionError("读取业务字段不应渲染模板");
        });
        JsonNode data = AgentCommandResultMapper.toolResult(objectMapper, "test", result).at("/blocks/0/data");
        assertThat(data.toString()).doesNotContain("internal-site", "image-only", "rows", "seed", "visualItems");
        JsonNode templateItems = objectMapper.valueToTree(WarframeWorldStateDisplayMapper.templateData(state).items());
        assertThat(data.path("items")).isEqualTo(templateItems);
        return data.at("/items/0");
    }
}
