package com.nnm.bot.warframe.runtime.pojo.vo.worldstate;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.nnm.bot.core.plugin.annotation.CommandTextHidden;
import com.nnm.bot.core.plugin.annotation.CommandTextInline;
import com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateDisplayMapper;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 单次查询的世界状态。只保存一份已过滤、按查询时刻冻结的条目，内部身份、图层和时点不对外序列化。 文字和 MCP 共用 items 白名单，模板需要的额外分组由回复层在选中模板后生成。
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record WarframeWorldStateVO(@JsonIgnore String command, @JsonIgnore Instant queriedAt,
    @JsonIgnore List<Map<?, ?>> rows, @JsonPropertyDescription("提示") String notice,
    @JsonPropertyDescription("钢铁之路保底") SteelPathBonusVO steelPathBonus, @JsonIgnore String headerImageUrl,
    @JsonIgnore String essenceImageUrl) {

    /** 嵌套字段已在映射阶段冻结，不持有上游可变容器。 */
    public WarframeWorldStateVO {
        rows = List.copyOf(rows);
    }

    /** 只公开玩家可用的结构化字段，空列表表示没有可用条目。 */
    @JsonProperty("items")
    @JsonInclude(JsonInclude.Include.ALWAYS)
    @JsonPropertyDescription("项目")
    public List<?> items() {
        return WarframeWorldStateDisplayMapper.items(this);
    }

    /** 仅供 HTML 模板消费。两组字段按相同的行顺序对齐。 */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record TemplateVO(List<?> items, String notice, List<Map<?, ?>> visualItems, String headerImageUrl,
        SteelPathBonusVO steelPathBonus) {
    }

    /** 固定物品与另抽赋能分开，候选列表不表示本次已获得的物品。 */
    @CommandTextInline
    public record SteelPathBonusVO(@JsonPropertyDescription("固定物品") String guaranteedItem,
        @JsonPropertyDescription("数量") int guaranteedCount, @JsonPropertyDescription("随机赋能数量") int arcaneDrawCount,
        @JsonPropertyDescription("候选赋能") List<String> arcaneCandidates) {
    }

    /** 商城分类及其当前商品名称。 */
    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record MarketCategoryVO(@JsonPropertyDescription("分类") String title,
        @JsonPropertyDescription("商品") List<String> inventory) {
    }

    /** 社区活动计数或本期寻呼机消息。 */
    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record CommunityActivityVO(@JsonPropertyDescription("标题") String title,
        @JsonPropertyDescription("说明") String description, @JsonPropertyDescription("目标") String item,
        @JsonPropertyDescription("当前进度") String current, @JsonPropertyDescription("目标数量") String goal,
        @JsonPropertyDescription("发布时间") String publishedAt) {
    }

    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record AlertVO(@JsonPropertyDescription("节点") String node, @JsonPropertyDescription("任务") String mission,
        @JsonPropertyDescription("阵营") String faction, @JsonPropertyDescription("等级") String level,
        @JsonPropertyDescription("奖励") String reward, @JsonPropertyDescription("结束") String expiry,
        @JsonPropertyDescription("剩余") String remaining, @CommandTextHidden String rewardCredits) {
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    @CommandTextInline
    public record SortieVO(@JsonPropertyDescription("目标") String boss, @JsonPropertyDescription("结束") String expiry,
        @JsonPropertyDescription("剩余") String remaining, @JsonPropertyDescription("任务") List<VariantVO> variants,
        @CommandTextHidden List<ShardCandidateVO> possibleShardVariants,
        @CommandTextHidden String shardSelectionStatus) {
    }

    /** 官方候选类型，不能当成玩家已获得的源力石。 */
    public record ShardCandidateVO(String name, boolean tauforged) {
    }

    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record VariantVO(@JsonPropertyDescription("节点") String node,
        @JsonPropertyDescription("任务") String missionType, @JsonPropertyDescription("条件") String modifier,
        @CommandTextHidden String systemName, @CommandTextHidden String baseFaction) {
    }

    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record MissionVO(@JsonPropertyDescription("节点") String node,
        @JsonPropertyDescription("任务") String missionType, @JsonPropertyDescription("遗物等级") String tier,
        @JsonPropertyDescription("精华") String essence, @JsonPropertyDescription("结束") String expiry,
        @JsonPropertyDescription("剩余") String remaining, @CommandTextHidden String systemName,
        @CommandTextHidden String nodeLevel, @CommandTextHidden String baseFaction, @CommandTextHidden Boolean hard,
        @CommandTextHidden Boolean voidStorm) {
    }

    /** 仲裁排期与社区统计，场数不足时不展示高效收益和评级。 */
    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record ArbitrationMissionVO(@JsonPropertyDescription("节点") String node,
        @JsonPropertyDescription("星球") String planet, @JsonPropertyDescription("时段") String label,
        @JsonPropertyDescription("倒计时") String countdown, @JsonPropertyDescription("任务") String missionType,
        @JsonPropertyDescription("阵营") String faction, @JsonPropertyDescription("典型精华/小时") String essenceAmount,
        @JsonPropertyDescription("高效精华/小时") String upperQuartileAmount,
        @JsonPropertyDescription("样本场次") String sampleCount, @JsonPropertyDescription("效率等级") String efficiencyGrade,
        @CommandTextHidden String essenceImageUrl, @JsonPropertyDescription("状态") String status,
        @JsonPropertyDescription("开始") String activation, @JsonPropertyDescription("结束") String expiry) {
    }

    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record CycleVO(@JsonPropertyDescription("地点") String name, @JsonPropertyDescription("状态") String state,
        @JsonPropertyDescription("结束") String expiry, @JsonPropertyDescription("剩余") String remaining) {
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    @CommandTextInline
    public record TraderVO(@JsonPropertyDescription("地点") String location, @JsonPropertyDescription("状态") String status,
        @JsonPropertyDescription("到达") String activation, @JsonPropertyDescription("离开") String expiry,
        @JsonPropertyDescription("库存") List<ProductVO> inventory) {
    }

    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record ProductVO(@JsonPropertyDescription("物品") String item, @JsonPropertyDescription("杜卡德金币") String ducats,
        @JsonPropertyDescription("现金") String credits) {
    }

    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record DealVO(@JsonPropertyDescription("物品") String item, @JsonPropertyDescription("折扣") String discount,
        @JsonPropertyDescription("价格") List<WarframeWorldPriceVO> prices, @JsonPropertyDescription("库存") String stock,
        @JsonPropertyDescription("已售") String sold, @JsonPropertyDescription("剩余") String remaining,
        @CommandTextHidden String expiry) {
    }

    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record InvasionVO(@JsonPropertyDescription("节点") String node,
        @JsonPropertyDescription("进度（%）") Float completion, @JsonPropertyDescription("进攻方奖励") String attackerReward,
        @JsonPropertyDescription("防守方奖励") String defenderReward,
        @JsonPropertyDescription("进攻方任务") String attackerMissions,
        @JsonPropertyDescription("防守方任务") String defenderMissions, @CommandTextHidden String attackerFaction,
        @CommandTextHidden String defenderFaction, @CommandTextHidden String systemName) {
    }

    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record OfferingVO(@JsonPropertyDescription("节点") String node, @JsonPropertyDescription("奖励") String reward,
        @JsonPropertyDescription("价格") String price, @JsonPropertyDescription("供应") String status,
        @JsonPropertyDescription("结束") String expiry, @JsonPropertyDescription("剩余") String remaining,
        @JsonPropertyDescription("下次预计") String nextAppearance, @CommandTextHidden String count,
        @CommandTextHidden String purchaseLimit, @CommandTextHidden String rotationNotice,
        @CommandTextHidden List<SteelRotationVO> rotation) {
    }

    /** 预计上架时间沿用商人服务的计算，顺位缺失时只保留已知信息。 */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record SteelRotationVO(String reward, String price, String count, String purchaseLimit, String status,
        String nextAppearance) {
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    @CommandTextInline
    public record BountyVO(@JsonPropertyDescription("集团") String syndicate,
        @JsonPropertyDescription("节点") List<String> nodes, @JsonPropertyDescription("刷新") String expiry,
        @JsonPropertyDescription("剩余") String remaining, @JsonPropertyDescription("赏金") List<JobVO> jobs,
        @JsonPropertyDescription("当前任务（社区补充）") List<SupplementalBountyVO> supplementalJobs,
        // 结构化结果保留同轮营地与据点明细，文字降级仍按原有长度和分组输出。
        @CommandTextHidden List<BountyCampVO> campBounties,
        @CommandTextHidden @JsonPropertyDescription("据点赏金") List<BountySiteVO> siteBounties,
        @JsonPropertyDescription("静态候选池") List<BountyRewardPoolVO> staticRewardPools,
        @JsonPropertyDescription("任务来源说明") String supplementNotice) {
    }

    /** 平原同一轮的小帐篷任务，保留任务与营地的对应关系。 */
    public record BountyCampVO(String label, List<String> missions) {
    }

    /** 同轮赏金按出发据点分组，保留同名任务在不同路线上的区别。 */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record BountySiteVO(String name, List<BountySiteJobVO> jobs) {
    }

    /** 已核对轮次的路线与任务条件，不含渲染资源、种子和静态候选奖励。 */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record BountySiteJobVO(Integer tier, String node, String missionType, String challengeDescription,
        String normalLevel, String steelPathLevel, Integer normalStanding, Integer steelPathStanding) {
    }

    /** 同轮补充赏金的可读任务内容和已确认的两种敌人等级。 */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    @CommandTextInline
    public record SupplementalBountyVO(@JsonPropertyDescription("节点") String node,
        @JsonPropertyDescription("任务") String missionType, @JsonPropertyDescription("条件") String challenge,
        @JsonPropertyDescription("说明") String description, @JsonPropertyDescription("队友") String ally,
        @JsonPropertyDescription("普通等级") String normalLevel, @JsonPropertyDescription("钢铁等级") String steelPathLevel,
        @CommandTextHidden Integer tier, @CommandTextHidden String systemName,
        @CommandTextHidden Integer normalStanding, @CommandTextHidden Integer steelPathStanding,
        @CommandTextHidden BountyRewardPoolVO candidateRewardPool) {
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    @CommandTextInline
    public record BountyRewardPoolVO(@JsonPropertyDescription("候选池") String name,
        @JsonPropertyDescription("候选奖励") List<BountyRewardVO> rewards, @CommandTextHidden String site,
        @CommandTextHidden String level) {
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    @CommandTextInline
    public record JobVO(@JsonPropertyDescription("任务") String type, @JsonPropertyDescription("说明") String description,
        @JsonPropertyDescription("等级") String level, @JsonPropertyDescription("最低段位") String minMR,
        @JsonPropertyDescription("各阶段声望") List<?> standingStages, @JsonPropertyDescription("区域") String location,
        @JsonPropertyDescription("剩余") String remaining, @JsonPropertyDescription("奖励") List<BountyRewardVO> rewards,
        @JsonPropertyDescription("奖励轮换") String rewardRotation, @JsonPropertyDescription("奖励说明") String rewardNotice) {
    }

    /** 保留来源字段的概率口径与阶段，图片合并同名奖励时不影响业务明细。 */
    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record BountyRewardVO(@JsonPropertyDescription("物品") String item,
        @JsonPropertyDescription("数量") String count, @JsonPropertyDescription("阶段") String stage,
        @JsonPropertyDescription("稀有度") String rarity, @CommandTextHidden Number probability,
        @CommandTextHidden Number chance, @CommandTextHidden Boolean fixedAcrossRotations) {
    }

    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record RewardVO(@JsonPropertyDescription("物品") String item, @JsonPropertyDescription("数量") String count,
        @JsonPropertyDescription("概率（%）") String chance, @JsonPropertyDescription("阶段") String stage,
        @JsonPropertyDescription("稀有度") String rarity) {
    }

    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record ChallengeVO(@JsonPropertyDescription("任务") String title,
        @JsonPropertyDescription("要求") String description, @JsonPropertyDescription("声望") String reputation,
        @JsonPropertyDescription("类型") String frequency, @CommandTextHidden String expiry,
        @CommandTextHidden String remaining, @CommandTextHidden String requiredCount, @CommandTextHidden String tip) {
    }

    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record ConstructionVO(@JsonPropertyDescription("项目") String name,
        @JsonPropertyDescription("建造进度（%）") String progress) {
    }

    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record OutpostVO(@JsonPropertyDescription("节点") String node,
        @JsonPropertyDescription("星区") String systemName, @JsonPropertyDescription("任务") String missionType,
        @JsonPropertyDescription("阵营") String faction, @JsonPropertyDescription("开始") String activation,
        @JsonPropertyDescription("结束") String expiry, @JsonPropertyDescription("剩余") String remaining,
        @JsonPropertyDescription("时间来源") String windowSource, @JsonPropertyDescription("说明") String description) {
    }

    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record ClanInitiativeVO(@JsonPropertyDescription("周次") String week,
        @JsonPropertyDescription("奖励区域") String region, @JsonPropertyDescription("奖励") List<ClanRewardVO> rewards) {
    }

    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record ClanRewardVO(@JsonPropertyDescription("物品") String item, @JsonPropertyDescription("数量") String count,
        @JsonPropertyDescription("积分门槛") String points, @JsonPropertyDescription("上游领取标记") String claimed) {
    }

    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record CircuitRewardVO(@JsonPropertyDescription("候选奖励") String item,
        @JsonPropertyDescription("轮次") String period, @CommandTextHidden String activation,
        @CommandTextHidden String expiry, @CommandTextHidden Boolean estimated) {
    }

    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record CalendarDayVO(@JsonPropertyDescription("游戏内日期") String date,
        @JsonPropertyDescription("事件") List<CalendarEventVO> events) {
    }

    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record CalendarEventVO(@JsonPropertyDescription("挑战") String challenge,
        @JsonPropertyDescription("说明") String description, @JsonPropertyDescription("奖励") String reward,
        @CommandTextHidden String fusionPoints) {
    }

    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record VaultTraderVO(@JsonPropertyDescription("地点") String location,
        @JsonPropertyDescription("开始") String activation, @JsonPropertyDescription("结束") String expiry,
        @JsonPropertyDescription("库存") List<VaultProductVO> inventory) {
    }

    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record VaultProductVO(@JsonPropertyDescription("物品") String item,
        @JsonPropertyDescription("阿耶精华") String ayaPrice, @JsonPropertyDescription("御品阿耶精华") String regalAyaPrice) {
    }

    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record NewsVO(@JsonPropertyDescription("标题") String title, @JsonPropertyDescription("链接") String link,
        @JsonPropertyDescription("发布") String publishedAt) {
    }

    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record FlashSaleVO(@JsonPropertyDescription("物品") String item,
        @JsonPropertyDescription("折扣") String discount,
        @JsonPropertyDescription("价格") List<WarframeWorldPriceVO> prices, @JsonPropertyDescription("结束") String expiry,
        @JsonPropertyDescription("剩余") String remaining) {
    }

    /** 当前科研轮次的简介、限制和任务。 */
    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record ArchimedeaVO(@JsonPropertyDescription("类型") String type, @JsonPropertyDescription("结束") String expiry,
        @JsonPropertyDescription("剩余") String remaining, @JsonPropertyDescription("说明") String description,
        @JsonPropertyDescription("个人词缀") List<String> personalModifiers,
        @JsonPropertyDescription("任务") List<ArchimedeaMissionVO> missions) {
    }

    /** 每项科研任务的任务说明、偏差和风险条件。 */
    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record ArchimedeaMissionVO(@JsonPropertyDescription("阵营") String faction,
        @JsonPropertyDescription("任务") String missionType, @JsonPropertyDescription("说明") String description,
        @JsonPropertyDescription("偏差") String deviation, @JsonPropertyDescription("偏差说明") String deviationDescription,
        @JsonPropertyDescription("风险") List<String> risks) {
    }

    /** 沉沦之地命令的周次和楼层。 */
    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record DescendiaWeekVO(@JsonPropertyDescription("结束") String expiry,
        @JsonPropertyDescription("奖励说明") String rewardStatus,
        @JsonPropertyDescription("楼层") List<DescendiaFloorVO> floors) {
    }

    /** 挑战与已确认的普通、钢铁奖励。 */
    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record DescendiaFloorVO(@JsonPropertyDescription("楼层") String floor,
        @JsonPropertyDescription("挑战") String challenge, @JsonPropertyDescription("模式") String type,
        @JsonPropertyDescription("普通奖励") String normalReward, @JsonPropertyDescription("钢铁奖励") String steelPathReward) {
    }

    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record WorldStateEntryVO(@JsonPropertyDescription("标题") String title,
        @JsonPropertyDescription("说明") String description, @JsonPropertyDescription("节点") String node,
        @JsonPropertyDescription("进度") String progress, @JsonPropertyDescription("目标") String goal,
        @JsonPropertyDescription("奖励") List<RewardVO> rewards, @JsonPropertyDescription("数值") String value,
        @JsonPropertyDescription("结束") String expiry, @JsonPropertyDescription("剩余") String remaining,
        @CommandTextHidden String rewardCredits) {
    }
}
