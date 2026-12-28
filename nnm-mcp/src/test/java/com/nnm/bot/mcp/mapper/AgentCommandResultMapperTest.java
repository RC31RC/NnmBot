package com.nnm.bot.mcp.mapper;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.watch.WarframeSubscriptionUsageVO;
import com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateDisplayMapper;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateVO.SteelPathBonusVO;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** 从真实命令 VO 验证 MCP 的数据边界，避免模板字段成为工具的隐式依赖。 */
class AgentCommandResultMapperTest {
    private final ObjectMapper objectMapper = new ObjectMapper();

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
            .toolResult(objectMapper,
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
        ObjectNode result = AgentCommandResultMapper.toolResult(objectMapper, CommandResult.html("", usage));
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
        JsonNode data = AgentCommandResultMapper.toolResult(objectMapper, result).at("/blocks/0/data");
        assertThat(data.toString()).doesNotContain("internal-site", "image-only", "rows", "seed", "visualItems");
        JsonNode templateItems = objectMapper.valueToTree(WarframeWorldStateDisplayMapper.templateData(state).items());
        assertThat(data.path("items")).isEqualTo(templateItems);
        return data.at("/items/0");
    }
}
