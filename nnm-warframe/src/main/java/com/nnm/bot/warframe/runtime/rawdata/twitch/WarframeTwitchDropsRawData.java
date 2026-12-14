package com.nnm.bot.warframe.runtime.rawdata.twitch;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.List;

/** Drops Alerts 的公开活动目录，只绑定游戏、活动、观看规则和奖励。 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record WarframeTwitchDropsRawData(Instant refreshedAt, List<GameRawData> games) {
    /** 以 Twitch 游戏 ID 标识目录分类，名称仅供源端展示。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GameRawData(String gameId,
        @JsonProperty("gameDisplayName")
        String displayName,
        @JsonProperty("gameBoxArtURL")
        String imageUrl,
        List<CampaignRawData> rewards) {}

    /** 发布方登记的活动时间窗与对应可领取奖励。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CampaignRawData(String id, String name, CategoryRawData game, Instant startAt, Instant endAt,
        @JsonProperty("imageURL")
        String imageUrl, ChannelRuleRawData allow, List<DropRawData> timeBasedDrops,
        List<ChannelRawData> liveChannels, Instant liveChannelsReadAt) {}

    /** 活动分区和奖励所属游戏分别使用 Twitch 游戏标识。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CategoryRawData(String id, String displayName) {}

    /** 仅在 Twitch 启用名单限制时使用渠道列表。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ChannelRuleRawData(
        @JsonProperty("isEnabled")
        Boolean enabled, List<ChannelRawData> channels) {}

    /** Twitch 频道的稳定身份、名称及直播时的实际分区与掉宝状态。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ChannelRawData(String id, String name, String login, String displayName, String gameId,
        Boolean dropsEnabled, Integer viewers) {}

    /** 单个掉宝的领取时间、观看与订阅要求。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DropRawData(String name, Instant startAt, Instant endAt, Integer requiredMinutesWatched,
        Integer requiredSubs, List<BenefitEdgeRawData> benefitEdges) {}

    /** 同一条领取规则可对应多项奖励。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BenefitEdgeRawData(BenefitRawData benefit) {}

    /** Twitch 提供的奖励身份、展示名、图片与发放类型。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BenefitRawData(String name, String distributionType, CategoryRawData game,
        @JsonProperty("imageAssetURL")
        String imageUrl) {}
}
