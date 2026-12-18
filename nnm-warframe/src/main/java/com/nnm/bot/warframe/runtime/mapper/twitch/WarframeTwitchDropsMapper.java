package com.nnm.bot.warframe.runtime.mapper.twitch;

import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.collection.CollUtil;
import com.nnm.bot.warframe.runtime.constant.WarframeTwitchDropsConstants;
import com.nnm.bot.warframe.runtime.pojo.dto.twitch.WarframeTwitchDropsSnapshotDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.twitch.WarframeTwitchDropsSnapshotDTO.CampaignDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.twitch.WarframeTwitchDropsSnapshotDTO.RewardDTO;
import com.nnm.bot.warframe.runtime.rawdata.twitch.WarframeTwitchDropsRawData;
import com.nnm.bot.warframe.runtime.rawdata.twitch.WarframeTwitchDropsRawData.BenefitEdgeRawData;
import com.nnm.bot.warframe.runtime.rawdata.twitch.WarframeTwitchDropsRawData.BenefitRawData;
import com.nnm.bot.warframe.runtime.rawdata.twitch.WarframeTwitchDropsRawData.CampaignRawData;
import com.nnm.bot.warframe.runtime.rawdata.twitch.WarframeTwitchDropsRawData.ChannelRawData;
import com.nnm.bot.warframe.runtime.rawdata.twitch.WarframeTwitchDropsRawData.ChannelRuleRawData;
import com.nnm.bot.warframe.runtime.rawdata.twitch.WarframeTwitchDropsRawData.DropRawData;
import com.nnm.bot.warframe.runtime.rawdata.twitch.WarframeTwitchDropsRawData.GameRawData;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

/** 在共享快照前确认目录时间和 Twitch 游戏身份，图片仅保留 Twitch CDN 地址。 */
public final class WarframeTwitchDropsMapper {
    private static final Duration CLOCK_TOLERANCE = Duration.ofMinutes(1);

    /** 禁止实例化。 */
    private WarframeTwitchDropsMapper() {}

    /**
     * @param feed 上游扫描到的全游戏目录
     * @param now 本次读取完成时间
     * @param maximumAge 可以展示的最大数据年龄
     * @return 当前有效的 Warframe 活动；空目录表示有效扫描未发现活动
     * @throws IllegalArgumentException 目录过期或目标类别的活动身份及时间窗无效
     */
    public static WarframeTwitchDropsSnapshotDTO snapshot(WarframeTwitchDropsRawData feed, Instant now,
        Duration maximumAge) {
        if (feed == null || feed.games() == null || feed.refreshedAt() == null
            || feed.refreshedAt().isBefore(now.minus(maximumAge))
            || feed.refreshedAt().isAfter(now.plus(CLOCK_TOLERANCE))) {
            throw new IllegalArgumentException("Missing or invalid Twitch Drops scan");
        }
        List<CampaignDTO> campaigns = new ArrayList<>();
        Set<String> knownIds = new HashSet<>();
        for (GameRawData category : feed.games()) {
            if (category == null || CharSequenceUtil.isBlank(category.gameId()))
                continue;
            boolean warframeCategory = WarframeTwitchDropsConstants.WARFRAME_GAME_ID.equals(category.gameId());
            if (warframeCategory && category.rewards() == null)
                throw new IllegalArgumentException("Invalid Warframe Twitch category");
            for (CampaignRawData raw : CollUtil.emptyIfNull(category.rewards())) {
                if (!warframeCategory && !hasWarframeBenefit(raw))
                    continue;
                CampaignDTO campaign = campaign(raw, category, warframeCategory, now, maximumAge);
                if (campaign.endsAt().isAfter(now) && (warframeCategory || !campaign.rewards().isEmpty())
                    && knownIds.add(campaign.id()))
                    campaigns.add(campaign);
            }
        }
        campaigns.sort(Comparator.comparing(CampaignDTO::startsAt).thenComparing(CampaignDTO::name));
        return new WarframeTwitchDropsSnapshotDTO(feed.refreshedAt(), List.copyOf(campaigns));
    }

    /** @return 其他直播分区的活动是否包含明确归属 Warframe 的奖励。 */
    private static boolean hasWarframeBenefit(CampaignRawData campaign) {
        return campaign != null && CollUtil.emptyIfNull(campaign.timeBasedDrops()).stream().filter(Objects::nonNull)
            .flatMap(WarframeTwitchDropsMapper::benefits).anyMatch(WarframeTwitchDropsMapper::isWarframeBenefit);
    }

    /** 保留活动的直播分区和有效频道，单项奖励按它自己的游戏身份筛选。 */
    private static CampaignDTO campaign(CampaignRawData campaign, GameRawData category, boolean warframeCategory,
        Instant now, Duration maximumAge) {
        if (campaign == null || CharSequenceUtil.isBlank(campaign.id()) || CharSequenceUtil.isBlank(campaign.name())
            || !validWindow(campaign.startAt(), campaign.endAt())
            || campaign.game() != null && !category.gameId().equals(campaign.game().id())) {
            throw new IllegalArgumentException("Invalid Warframe Twitch campaign");
        }
        ChannelRuleRawData rule = campaign.allow();
        String imageUrl = CharSequenceUtil.blankToDefault(image(campaign.imageUrl()), image(category.imageUrl()));
        String categoryName = CharSequenceUtil.firstNonBlank(category.displayName(),
            campaign.game() == null ? null : campaign.game().displayName(), warframeCategory ? "Warframe" : null);
        List<RewardDTO> rewards = CollUtil.emptyIfNull(campaign.timeBasedDrops()).stream().filter(Objects::nonNull)
            .flatMap(drop -> rewards(drop, campaign, warframeCategory).stream()).distinct().toList();
        return new CampaignDTO(campaign.id(), campaign.name().strip(), categoryName, campaign.startAt(),
            campaign.endAt(), imageUrl, rule == null ? null : rule.enabled(), channels(rule),
            liveChannels(campaign, category.gameId(), now, maximumAge), rewards);
    }

    /** 未限制或名单未知时保留规则状态，避免把缺省字段渲染为全分区可领。 */
    private static List<String> channels(ChannelRuleRawData rule) {
        if (rule == null || !Boolean.TRUE.equals(rule.enabled()))
            return List.of();
        return CollUtil.emptyIfNull(rule.channels()).stream().filter(Objects::nonNull)
            .map(WarframeTwitchDropsMapper::channelName).filter(CharSequenceUtil::isNotBlank).distinct().toList();
    }

    /** 使用最近一次直播扫描中分区正确、启用掉宝且满足活动频道规则的频道。 */
    private static List<String> liveChannels(CampaignRawData campaign, String categoryId, Instant now,
        Duration maximumAge) {
        Instant readAt = campaign.liveChannelsReadAt();
        ChannelRuleRawData rule = campaign.allow();
        if (readAt == null || readAt.isBefore(now.minus(maximumAge)) || readAt.isAfter(now.plus(CLOCK_TOLERANCE))
            || rule == null || rule.enabled() == null)
            return List.of();
        Set<String> allowedIds = new HashSet<>();
        if (Boolean.TRUE.equals(rule.enabled()))
            CollUtil.emptyIfNull(rule.channels()).stream().filter(Objects::nonNull).map(ChannelRawData::id)
                .filter(CharSequenceUtil::isNotBlank).forEach(allowedIds::add);
        return CollUtil.emptyIfNull(campaign.liveChannels()).stream().filter(Objects::nonNull)
            .filter(channel -> Boolean.TRUE.equals(channel.dropsEnabled()) && categoryId.equals(channel.gameId()))
            .filter(channel -> !rule.enabled() || allowedIds.contains(channel.id()))
            .sorted(Comparator.comparing(ChannelRawData::viewers, Comparator.nullsLast(Comparator.reverseOrder())))
            .map(WarframeTwitchDropsMapper::channelName).filter(CharSequenceUtil::isNotBlank).distinct().toList();
    }

    /** @return 在卡片内可识别的 Twitch 频道名称。 */
    private static String channelName(ChannelRawData channel) {
        return CharSequenceUtil
            .trimToNull(CharSequenceUtil.firstNonBlank(channel.displayName(), channel.login(), channel.name()));
    }

    /** @return 掉宝规则中有具体身份的奖励。 */
    private static Stream<BenefitRawData> benefits(DropRawData drop) {
        return CollUtil.emptyIfNull(drop.benefitEdges()).stream().filter(Objects::nonNull)
            .map(BenefitEdgeRawData::benefit).filter(Objects::nonNull);
    }

    /** @return Twitch 是否明确把这项奖励登记在 Warframe 下。 */
    private static boolean isWarframeBenefit(BenefitRawData benefit) {
        return benefit.game() != null && WarframeTwitchDropsConstants.WARFRAME_GAME_ID.equals(benefit.game().id());
    }

    /** 保存同一领取条件下的各个奖励；缺少奖励明细时可展示上游掉宝标题。 */
    private static List<RewardDTO> rewards(DropRawData drop, CampaignRawData campaign, boolean warframeCategory) {
        Instant startsAt = drop.startAt() == null ? campaign.startAt() : drop.startAt();
        Instant endsAt = drop.endAt() == null ? campaign.endAt() : drop.endAt();
        if (!validWindow(startsAt, endsAt) || startsAt.isBefore(campaign.startAt()) || endsAt.isAfter(campaign.endAt()))
            return List.of();
        List<BenefitRawData> publishedBenefits = benefits(drop).toList();
        List<RewardDTO> rewards = publishedBenefits.stream()
            .filter(benefit -> isWarframeBenefit(benefit) || warframeCategory && benefit.game() == null)
            .filter(benefit -> CharSequenceUtil.isNotBlank(benefit.name()))
            .map(benefit -> reward(drop, benefit, startsAt, endsAt)).toList();
        if (publishedBenefits.isEmpty() && warframeCategory && CharSequenceUtil.isNotBlank(drop.name()))
            return List.of(reward(drop, new BenefitRawData(drop.name(), null, null, null), startsAt, endsAt));
        return rewards;
    }

    /** 直接使用结构化观看时长、订阅数和奖励类型。 */
    private static RewardDTO reward(DropRawData drop, BenefitRawData benefit, Instant startsAt, Instant endsAt) {
        return new RewardDTO(benefit.name().strip(), benefit.distributionType(), image(benefit.imageUrl()),
            drop.requiredMinutesWatched(), drop.requiredSubs(), startsAt, endsAt);
    }

    /** @return 时间窗的结束必须晚于开始。 */
    private static boolean validWindow(Instant start, Instant end) {
        return start != null && end != null && end.isAfter(start);
    }

    /** 仅使用 Twitch 官方 CDN 的 HTTPS 图片；无效字段不影响活动时间与文字。 */
    private static String image(String raw) {
        if (CharSequenceUtil.isBlank(raw))
            return null;
        try {
            URI uri = URI.create(raw.strip());
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getUserInfo() == null
                && WarframeTwitchDropsConstants.TWITCH_IMAGE_HOST.equalsIgnoreCase(uri.getHost())
                && (uri.getPort() == -1 || uri.getPort() == 443) ? uri.toASCIIString() : null;
        } catch (IllegalArgumentException invalidUrl) {
            return null;
        }
    }
}
