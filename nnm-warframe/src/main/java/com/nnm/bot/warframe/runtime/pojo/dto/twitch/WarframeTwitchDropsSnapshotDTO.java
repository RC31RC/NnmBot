package com.nnm.bot.warframe.runtime.pojo.dto.twitch;

import java.time.Instant;
import java.util.List;

/** 从公开目录确认的 Warframe 活动快照，只共享本游戏的公告与领取规则。 */
public record WarframeTwitchDropsSnapshotDTO(Instant refreshedAt, List<CampaignDTO> campaigns) {

    /** 活动时间窗、封面和参与频道范围。频道名单开启但缺失时保留受限状态。 */
    public record CampaignDTO(String id, String name, String categoryName, Instant startsAt, Instant endsAt,
        String imageUrl, Boolean channelRestricted, List<String> channels, List<String> liveChannels,
        List<RewardDTO> rewards) {
    }

    /** 每项奖励的领取条件和生效时间。空条件表示源端没有提供该项数值。 */
    public record RewardDTO(String name, String distributionType, String imageUrl, Integer watchMinutes,
        Integer requiredSubscriptions, Instant startsAt, Instant endsAt) {
    }
}
