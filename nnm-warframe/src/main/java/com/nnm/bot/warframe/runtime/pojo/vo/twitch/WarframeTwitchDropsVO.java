package com.nnm.bot.warframe.runtime.pojo.vo.twitch;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.nnm.bot.core.plugin.annotation.CommandTextInline;
import java.util.List;

/** 群聊掉宝卡片与文本降级共用的活动数据。 */
public record WarframeTwitchDropsVO(
    @JsonPropertyDescription("活动")
    List<CampaignVO> campaigns,
    @JsonPropertyDescription("资料更新（北京时间）")
    String refreshedAt,
    @JsonPropertyDescription("查询结果")
    String notice) {

    /** 活动时间与参与范围独立展示，避免从英文描述推断条件。 */
    public record CampaignVO(
        @JsonPropertyDescription("活动")
        String name,
        @JsonPropertyDescription("状态")
        String status,
        @JsonPropertyDescription("北京时间")
        String window,
        String imageUrl,
        @JsonPropertyDescription("参与频道")
        String channels,
        @JsonPropertyDescription("奖励")
        List<RewardVO> rewards) {}

    /** 奖励图片和结构化的观看或订阅要求。 */
    @CommandTextInline
    public record RewardVO(
        @JsonPropertyDescription("奖励")
        String name,
        @JsonPropertyDescription("类型")
        String kind, String imageUrl,
        @JsonPropertyDescription("领取条件")
        String condition,
        @JsonPropertyDescription("奖励时段（北京时间）")
        String window) {}
}
