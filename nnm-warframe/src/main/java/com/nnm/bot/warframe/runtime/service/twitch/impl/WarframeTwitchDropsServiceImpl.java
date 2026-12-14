package com.nnm.bot.warframe.runtime.service.twitch.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemResolutionDTO;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeItemResolverService;
import com.nnm.bot.warframe.runtime.cache.WarframeTwitchDropsCache;
import com.nnm.bot.warframe.runtime.client.twitch.WarframeTwitchDropsHttpExchange;
import com.nnm.bot.warframe.runtime.config.twitch.WarframeTwitchDropsProperties;
import com.nnm.bot.warframe.runtime.constant.WarframeTwitchDropsConstants;
import com.nnm.bot.warframe.runtime.mapper.twitch.WarframeTwitchDropsMapper;
import com.nnm.bot.warframe.runtime.pojo.dto.twitch.WarframeTwitchDropsSnapshotDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.twitch.WarframeTwitchDropsSnapshotDTO.CampaignDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.twitch.WarframeTwitchDropsSnapshotDTO.RewardDTO;
import com.nnm.bot.warframe.runtime.rawdata.twitch.WarframeTwitchDropsRawData;
import com.nnm.bot.warframe.runtime.service.twitch.WarframeTwitchDropsService;
import jakarta.annotation.Resource;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

/** 从结构化活动目录提取 Warframe 项，再读已采纳词库补充可确认的中文奖励名。 */
@Slf4j
@Service
public class WarframeTwitchDropsServiceImpl implements WarframeTwitchDropsService {
    /** 通过限时 HTTP 声明式代理查询公开目录。 */
    @Resource
    private WarframeTwitchDropsHttpExchange twitchDropsHttp;
    /** 同一集群中的活动快照和请求间隔。 */
    @Resource
    private WarframeTwitchDropsCache twitchDropsCache;
    /** 公开来源连接及时间预算。 */
    @Resource
    private WarframeTwitchDropsProperties twitchDropsProperties;
    /** 仅用完整名称精确确认游戏奖励翻译。 */
    @Resource
    private WarframeItemResolverService itemResolver;
    /** 缓存新鲜度、活动截止时间和刷新时点。 */
    @Resource
    private Clock warframeClock;

    /** {@inheritDoc} */
    @Override
    public Optional<WarframeTwitchDropsSnapshotDTO> query() {
        if (twitchDropsCache.reserveRefresh(twitchDropsProperties.getMinimumRefreshInterval())) {
            refresh();
        }
        Instant now = warframeClock.instant();
        Instant oldestAccepted = now.minus(twitchDropsProperties.getMaximumSnapshotAge());
        return twitchDropsCache.latest().filter(snapshot -> !snapshot.refreshedAt().isBefore(oldestAccepted))
            .map(snapshot -> new WarframeTwitchDropsSnapshotDTO(snapshot.refreshedAt(), snapshot.campaigns().stream()
                .filter(campaign -> campaign.endsAt().isAfter(now)).toList()));
    }

    /** 请求名额已认领。仅在目录通过校验且扫描时间未回退时更新共享快照。 */
    private void refresh() {
        WarframeTwitchDropsSnapshotDTO snapshot;
        try {
            ResponseEntity<WarframeTwitchDropsRawData> response = twitchDropsHttp.fetch();
            if (!response.getStatusCode().is2xxSuccessful()) {
                log.warn("Twitch 掉宝目录刷新失败 HTTP={}", response.getStatusCode().value());
                return;
            }
            snapshot = WarframeTwitchDropsMapper.snapshot(response.getBody(), warframeClock.instant(),
                twitchDropsProperties.getMaximumSnapshotAge());
        } catch (RestClientException | IllegalArgumentException failure) {
            log.warn("Twitch 掉宝目录刷新失败 原因={}", failure.getClass().getSimpleName());
            return;
        }
        Optional<WarframeTwitchDropsSnapshotDTO> previous = twitchDropsCache.latest();
        if (previous.isPresent() && snapshot.refreshedAt().isBefore(previous.get().refreshedAt()))
            return;
        twitchDropsCache.publish(localized(snapshot), twitchDropsProperties.getMaximumSnapshotAge());
    }

    /** 只替换官方物品表能精确对应的游戏奖励名。 */
    private WarframeTwitchDropsSnapshotDTO localized(WarframeTwitchDropsSnapshotDTO snapshot) {
        Map<String, String> localizedNames = new HashMap<>();
        List<CampaignDTO> campaigns = snapshot.campaigns().stream().map(campaign -> new CampaignDTO(
            campaign.id(), campaign.name(), campaign.categoryName(), campaign.startsAt(), campaign.endsAt(),
            campaign.imageUrl(), campaign.channelRestricted(), campaign.channels(), campaign.liveChannels(),
            campaign.rewards().stream()
                .map(reward -> localized(reward, localizedNames)).toList())).toList();
        return new WarframeTwitchDropsSnapshotDTO(snapshot.refreshedAt(), campaigns);
    }

    /** Twitch 聊天徽章使用活动正式名称。游戏内物品只有唯一精确命中时才采用中文名。 */
    private RewardDTO localized(RewardDTO reward, Map<String, String> localizedNames) {
        if (!WarframeTwitchDropsConstants.GAME_ITEM.equals(reward.distributionType()))
            return reward;
        String name = localizedNames.computeIfAbsent(reward.name(), this::localizedName);
        return new RewardDTO(name, reward.distributionType(), reward.imageUrl(), reward.watchMinutes(),
            reward.requiredSubscriptions(), reward.startsAt(), reward.endsAt());
    }

    /** @return 已采纳的中文奖励名，缺少唯一对应时保留发布名。 */
    private String localizedName(String originalName) {
        WarframeItemResolutionDTO resolution = itemResolver.resolveExact(originalName);
        return resolution.found() ? CharSequenceUtil.blankToDefault(resolution.item().getLocalizedName(), originalName)
            : originalName;
    }
}
