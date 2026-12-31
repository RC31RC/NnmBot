package com.nnm.bot.warframe.persistent.official.service.rewards.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.normalization.WarframeRelicName;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemNameDTO;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeItemResolverService;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.constant.WarframeRelicEra;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.OfficialRelicDTO.LocationsDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.OfficialRelicDTO.StatesKeyRewardsDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.OfficialRelicDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.WarframeRelicDetailsDTO.*;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.WarframeRelicDetailsDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.WarframeRelicSourceDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.WarframeRelicSourcesDTO.PartDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.WarframeRelicSourcesDTO;
import com.nnm.bot.warframe.persistent.official.repository.rewards.OfficialRelicRepository;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialSelectionService;
import com.nnm.bot.warframe.persistent.official.service.rewards.WarframeRelicService;
import jakarta.annotation.Resource;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import static com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.OFFICIAL_SOURCE_CODE;
import static com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues.*;

/** 分开处理精确遗物明细与按奖励名称反查的来源清单。 */
@Service
public class WarframeRelicServiceImpl implements WarframeRelicService {
    /** 详情关键词在已选中的根、奖励和地点内复核。 */
    @Resource
    private WarframeOfficialSelectionService warframeOfficialSelectionService;

    /** 只为单枚奖池和地点查询加载关系树。 */
    @Resource
    private WarframeOfficialLookupService warframeOfficialLookupService;

    /** 完整资料与轻量反查共用同一套来源优先级。 */
    @Resource
    private OfficialRelicRepository officialRelicRepository;
    /** 使用当前受管别名快照，不让模型翻译玩家俗称。 */
    @Resource
    private WarframeItemResolverService warframeItemResolverService;

    /** 按物品身份及遗物根去重，防止四档精炼重复，并保留同一遗物中的不同部件。 */
    @Override
    public WarframeRelicSourcesDTO findRewardSources(String keyword) {
        String input = CharSequenceUtil.trimToEmpty(keyword);
        if (input.isEmpty() || WarframeRelicName.from(input).isPresent() || Arrays.stream(WarframeRelicEra.values())
            .anyMatch(era -> era.chinese().equals(input) || era.english().equalsIgnoreCase(input)))
            return new WarframeRelicSourcesDTO(input, List.of(), 0, List.of());
        WarframeItemNameDTO name = warframeItemResolverService.resolveName(input);
        WarframeRelicSourcesDTO direct = rewardSources(input, name.candidates());
        if (!direct.parts().isEmpty() || !direct.choices().isEmpty())
            return direct;
        // 正式奖励与原有片段都未命中时，才用保留版本和部件的纠错词重新核实。
        WarframeItemNameDTO suggestions =
            warframeItemResolverService.suggestQueryNames(input, List.of(WarframeOfficialDataDomain.WEAPON));
        return suggestions.candidates().isEmpty() ? direct : rewardSources(input, suggestions.candidates());
    }

    /** 只对真实歧义增加一次批量核验。唯一目标仍使用原有的轻量反查和部件归组。 */
    private WarframeRelicSourcesDTO rewardSources(String input, List<String> candidates) {
        List<String> targets =
            candidates.size() > 1 ? officialRelicRepository.findRewardTargets(candidates) : candidates;
        if (targets.size() != 1)
            return new WarframeRelicSourcesDTO(input, List.of(), 0, targets);
        String target = targets.getFirst();
        List<String> terms = Arrays.stream(target.split("(?U)\\s+")).distinct().toList();
        Map<String, Map<Long, WarframeRelicSourceDTO>> parts = new LinkedHashMap<>();
        for (WarframeRelicSourceDTO row : officialRelicRepository.findRewardSources(terms)) {
            if (!WarframeNameNormalizer.isReadableDisplayName(row.rewardName())
                || !WarframeNameNormalizer.isReadableDisplayName(row.relicName()))
                continue;
            String identity = first(row.itemKey(), row.rewardName());
            parts.computeIfAbsent(identity, ignored -> new LinkedHashMap<>()).putIfAbsent(row.relicId(), row);
        }
        List<PartDTO> rewards = new ArrayList<>();
        for (Map<Long, WarframeRelicSourceDTO> sources : parts.values()) {
            WarframeRelicSourceDTO reward = sources.values().iterator().next();
            rewards.add(new PartDTO(reward.rewardName(), reward.iconUrl(), List.copyOf(sources.values())));
        }
        rewards.sort(Comparator.comparing(PartDTO::rewardName));
        int relicCount = (int)parts.values().stream().flatMap(part -> part.keySet().stream()).distinct().count();
        return new WarframeRelicSourcesDTO(target, List.copyOf(rewards), relicCount, List.of());
    }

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
