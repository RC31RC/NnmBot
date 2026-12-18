package com.nnm.bot.warframe.plugin.runtime.twitch;

import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyAction;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.constant.WarframeTwitchDropsConstants;
import com.nnm.bot.warframe.runtime.mapper.WarframeTimeDisplay;
import com.nnm.bot.warframe.runtime.pojo.dto.twitch.WarframeTwitchDropsSnapshotDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.twitch.WarframeTwitchDropsSnapshotDTO.CampaignDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.twitch.WarframeTwitchDropsSnapshotDTO.RewardDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.twitch.WarframeTwitchDropsVO;
import com.nnm.bot.warframe.runtime.pojo.vo.twitch.WarframeTwitchDropsVO.CampaignVO;
import com.nnm.bot.warframe.runtime.pojo.vo.twitch.WarframeTwitchDropsVO.RewardVO;
import com.nnm.bot.warframe.runtime.service.twitch.WarframeTwitchDropsService;
import jakarta.annotation.Resource;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** 查询 Warframe 正在进行和即将开始的 Twitch 掉宝。 */
@BotPluginCommand(code = WarframeCommandCodes.TWITCH_DROPS)
public final class TwitchDropsPlugin extends BotPlugin<Void> {
    private static final int CAMPAIGNS_PER_CARD = 12;
    private static final int CHANNELS_PER_CAMPAIGN = 5;

    /** 按需查询公开掉宝目录并复用共享快照。 */
    @Resource
    private WarframeTwitchDropsService warframeTwitchDropsService;
    /** 命令执行时准确区分活动待开始、进行中及已结束。 */
    @Resource
    private Clock warframeClock;

    /** 组装一张活动卡片和 Twitch 入口，渠道按能力编排成一条回复。 */
    @Override
    public CommandResult handle(CommandInvocation invocation, Void parsed) {
        WarframeTwitchDropsVO view =
            warframeTwitchDropsService.query().map(snapshot -> view(snapshot, warframeClock.instant()))
                .orElseGet(() -> new WarframeTwitchDropsVO(List.of(), null, "掉宝目录暂不可用，请稍后重试"));
        return CommandResult.of(List.of(new ReplyBlock.HtmlData<>(view),
            new ReplyBlock.Actions(List.of(
                new ReplyAction.Link("掉宝活动", WarframeTwitchDropsConstants.CAMPAIGN_PAGE, false),
                new ReplyAction.Link("掉宝库存", WarframeTwitchDropsConstants.INVENTORY_PAGE, false),
                new ReplyAction.Link("关联账号", WarframeTwitchDropsConstants.LINK_ACCOUNT_PAGE, false)))));
    }

    /** 有效空目录与读取失败分别给出提示。 */
    private static WarframeTwitchDropsVO view(WarframeTwitchDropsSnapshotDTO snapshot, Instant now) {
        List<CampaignVO> campaigns = snapshot.campaigns().stream().limit(CAMPAIGNS_PER_CARD)
            .map(campaign -> campaign(campaign, now)).toList();
        String notice = null;
        if (campaigns.isEmpty())
            notice = "当前没有已公布的 Warframe 掉宝活动";
        else if (snapshot.campaigns().size() > CAMPAIGNS_PER_CARD)
            notice = "显示最早的 %d 场，共 %d 场，完整列表见 Twitch 掉宝活动。"
                .formatted(CAMPAIGNS_PER_CARD, snapshot.campaigns().size());
        return new WarframeTwitchDropsVO(campaigns, WarframeTimeDisplay.format(snapshot.refreshedAt()), notice);
    }

    /** 保留整场活动的北京时间，以及仍有效的单项领取条件。 */
    private static CampaignVO campaign(CampaignDTO campaign, Instant now) {
        return new CampaignVO(campaign.name(), campaign.startsAt().isAfter(now) ? "即将开始" : "进行中",
            window(campaign.startsAt(), campaign.endsAt()), campaign.imageUrl(), channels(campaign),
            campaign.rewards().stream().filter(reward -> reward.endsAt().isAfter(now))
                .map(reward -> reward(reward, campaign)).toList());
    }

    /** 名单未提供时显示真实限制状态，由 Twitch 页面列出允许的频道。 */
    private static String channels(CampaignDTO campaign) {
        List<String> details = new ArrayList<>(2);
        if (Boolean.FALSE.equals(campaign.channelRestricted())) {
            String category = campaign.categoryName() == null ? "活动分区" : campaign.categoryName() + " 分区";
            details.add(category + "内启用掉宝的频道");
        } else if (Boolean.TRUE.equals(campaign.channelRestricted())) {
            details.add(campaign.channels().isEmpty() ? "指定频道，名单见 Twitch" : channelNames(campaign.channels()));
        }
        if (!campaign.liveChannels().isEmpty())
            details.add("最近直播名单 " + channelNames(campaign.liveChannels()));
        return details.isEmpty() ? null : String.join(" · ", details);
    }

    /** @return 保留实际频道总数的紧凑名单。 */
    private static String channelNames(List<String> channels) {
        String names = String.join("、", channels.stream().limit(CHANNELS_PER_CAMPAIGN).toList());
        return channels.size() > CHANNELS_PER_CAMPAIGN ? names + " 等 " + channels.size() + " 个频道" : names;
    }

    /** 观看分钟数与订阅数量分别输出，不把订阅活动误写成观看掉宝。 */
    private static RewardVO reward(RewardDTO reward, CampaignDTO campaign) {
        String kind = switch (reward.distributionType()) {
            case WarframeTwitchDropsConstants.CHAT_BADGE -> "Twitch 聊天徽章";
            case WarframeTwitchDropsConstants.GAME_ITEM -> "游戏内奖励";
            case null, default -> null;
        };
        List<String> conditions = new ArrayList<>();
        if (reward.watchMinutes() != null && reward.watchMinutes() > 0)
            conditions.add("观看 " + reward.watchMinutes() + " 分钟");
        if (reward.requiredSubscriptions() != null && reward.requiredSubscriptions() > 0)
            conditions.add("订阅要求 " + reward.requiredSubscriptions() + " 份");
        String rewardWindow = reward.startsAt().equals(campaign.startsAt()) && reward.endsAt().equals(campaign.endsAt())
            ? null : window(reward.startsAt(), reward.endsAt());
        return new RewardVO(reward.name(), kind, reward.imageUrl(),
            conditions.isEmpty() ? null : String.join(" · ", conditions), rewardWindow);
    }

    /** @return 北京时间起止时段。 */
    private static String window(Instant startsAt, Instant endsAt) {
        return WarframeTimeDisplay.format(startsAt) + " – " + WarframeTimeDisplay.format(endsAt);
    }
}
