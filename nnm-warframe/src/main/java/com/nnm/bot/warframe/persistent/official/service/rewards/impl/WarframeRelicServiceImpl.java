package com.nnm.bot.warframe.persistent.official.service.rewards.impl;

import cn.hutool.core.text.CharSequenceUtil;

import static com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.OFFICIAL_SOURCE_CODE;
import static com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues.*;
import com.nnm.bot.warframe.normalization.WarframeRelicName;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.OfficialRelicDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.WarframeRelicDetailsDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.WarframeRelicDetailsDTO.*;
import com.nnm.bot.warframe.persistent.official.repository.rewards.OfficialRelicRepository;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialSelectionService;
import com.nnm.bot.warframe.persistent.official.service.rewards.WarframeRelicService;
import jakarta.annotation.Resource;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.OfficialRelicDTO.LocationsDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.OfficialRelicDTO.StatesKeyRewardsDTO;
import java.util.Map;

@Service
public class WarframeRelicServiceImpl implements WarframeRelicService {
    @Resource
    private WarframeOfficialSelectionService warframeOfficialSelectionService;

    @Resource
    private WarframeOfficialLookupService warframeOfficialLookupService;

    @Resource
    private OfficialRelicRepository officialRelicRepository;

    /**
     * 按名称或奖励关键词查询遗物及各精炼等级的奖励详情。
     *
     * @param keyword 筛选使用的关键词。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<WarframeRelicDetailsDTO> findDetails(String keyword) {
        String query = keyword == null ? "" : CharSequenceUtil.trim(keyword);
        boolean exactRelic = WarframeRelicName.from(query).isPresent();
        List<WarframeRelicDetailsDTO> result = new ArrayList<>();
        List<Long> candidateIds = officialRelicRepository.findPreferredRelicIds(query);
        Map<Long, WarframeOfficialRecordReadDTO> loaded =
            warframeOfficialLookupService.recordsByIds(WarframeOfficialDataDomain.RELIC, candidateIds);
        for (Long id : candidateIds) {
            WarframeOfficialRecordReadDTO root = loaded.get(id);
            if (root == null)
                continue;
            OfficialRelicDTO officialRelic = (OfficialRelicDTO)root.data();
            if (officialRelic.getStates() == null)
                continue;
            officialRelic.getStates().forEach((quality, value) -> {
                List<RewardDTO> rewards = new ArrayList<>();
                List<DropDTO> drops = new ArrayList<>();
                for (StatesKeyRewardsDTO reward : values(value.getRewards())) {
                    rewards.add(new RewardDTO(
                        first(reward.getItemNameZh(), reward.getItemNameEn(), reward.getItemName(),
                            reward.getRewardName()),
                        first(reward.getRarity()), probability(reward.getDropChancePercent(), reward.getProbability()),
                        reward.getItemCount(), reward.getItemIconUrl(), reward.getItemMarketSlug(),
                        reward.getItemUniqueName()));
                }
                for (LocationsDTO drop : values(officialRelic.getLocations())) {
                    drops.add(new DropDTO(first(drop.getSourceZh(), drop.getSource()), first(drop.getRarity()),
                        probability(drop.getDropChancePercent(), drop.getProbability())));
                }
                String label = name(root);
                RelicDTO relic = new RelicDTO(root.bkey(), label, value.getVaultedAt() == null ? null : true, quality,
                    first(value.getIcon()), first(value.getIconUrl()), OFFICIAL_SOURCE_CODE);
                if (exactRelic || warframeOfficialSelectionService.matches(root, query)
                    || rewards.stream().anyMatch(row -> CharSequenceUtil.containsIgnoreCase(row.rewardName(), query))
                    || drops.stream().anyMatch(row -> CharSequenceUtil.containsIgnoreCase(row.locationText(), query))) {
                    result.add(new WarframeRelicDetailsDTO(relic, rewards, drops));
                }
            });
        }
        return result;
    }

    /**
     * 显式百分数优先，否则将概率比例转换为百分数。
     *
     * @param percent 百分比。
     * @param ratio 比值。
     * @return 当前操作计算或读取的数值。
     */
    private static BigDecimal probability(BigDecimal percent, BigDecimal ratio) {
        return percent != null ? percent : ratio == null ? null : ratio.multiply(BigDecimal.valueOf(100));
    }
}
