package com.nnm.bot.warframe.persistent.official.service.reference.impl;

import java.util.function.Function;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.OfficialRivenDefinitionDTO;
import java.util.HashSet;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.OfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.OfficialRivenWeaponDTO;
import com.nnm.bot.warframe.persistent.official.repository.upgrades.OfficialRivenWeaponRepository;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordDTO;
import com.nnm.bot.warframe.persistent.official.repository.support.OfficialRepositoryRegistry;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.OfficialRewardPoolDTO;
import java.util.stream.Collectors;
import java.util.Set;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.OfficialDropTableDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.world.OfficialRegionDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.world.WarframeOfficialRegionDTO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialRecordReadService;
import com.nnm.bot.warframe.persistent.official.service.reference.WarframeOfficialReferenceReviewService;
import jakarta.annotation.Resource;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;

/** 映射审核直接读取当前事务中的已采纳资料。 */
@Service
public class WarframeOfficialReferenceReviewServiceImpl implements WarframeOfficialReferenceReviewService {
    /** 批量选择已启用、优先级最高的业务记录。 */
    @Resource
    private WarframeOfficialRecordReadService warframeOfficialRecordReadService;

    /** 直接核对当前事务中的正式主表，仅取摘要，不展开图片、赋能等详情。 */
    @Resource
    private OfficialRepositoryRegistry officialRepositoryRegistry;

    /** 按市场编码筛出紫卡武器主键，仅回读命中的已采纳记录。 */
    @Resource
    private OfficialRivenWeaponRepository officialRivenWeaponRepository;

    /** {@inheritDoc} 先按主表的采纳规则筛选，避免命中已被自维护版本覆盖的旧市场编码。 */
    @Override
    public boolean containsWeaponSlugs(Set<String> slugs) {
        List<Long> ids = officialRivenWeaponRepository
            .findBy(officialRivenWeaponRepository.preferredEnabled()
                .and((root, query, builder) -> root.join("officialRivenWeaponMarketListingsItemsRows").get("slug")
                    .in(slugs)),
                query -> query.as(OfficialNameDTO.class).all())
            .stream().map(OfficialNameDTO::getId).distinct().toList();
        Set<String> found = new HashSet<>();
        for (WarframeOfficialRecordReadDTO record : warframeOfficialRecordReadService
            .recordsByIds(WarframeOfficialDataDomain.RIVEN_WEAPON, ids)) {
            if (record.data() instanceof OfficialRivenWeaponDTO weapon && weapon.getMarketListings() != null)
                weapon.getMarketListings().forEach(listing -> found.add(listing.getSlug()));
        }
        return found.containsAll(slugs);
    }

    /** {@inheritDoc} 仅编辑官方标签时读取一次已采纳的紫卡类别。 */
    @Override
    public boolean containsRivenTags(Set<String> tags) {
        Set<String> found = new HashSet<>();
        for (WarframeOfficialRecordReadDTO record : warframeOfficialRecordReadService
            .records(WarframeOfficialDataDomain.RIVEN_DEFINITION)) {
            if (record.data() instanceof OfficialRivenDefinitionDTO definition
                && definition.getUpgradeEntries() != null)
                definition.getUpgradeEntries().stream()
                    .filter(entry -> entry.getUpgradeValues() != null && !entry.getUpgradeValues().isEmpty())
                    .forEach(entry -> found.add(entry.getTag()));
        }
        return found.containsAll(tags);
    }

    /** {@inheritDoc} 只在维护同名奖励时读取轻量资源目录，不允许把玩家别名混入解析规则。 */
    @Override
    public boolean requiresRewardMappings(Map<String, String> rewards) {
        Map<String,
            WarframeOfficialRecordDTO> labels = officialRepositoryRegistry
                .require(WarframeOfficialDataDomain.ITEM_LOCALIZATION).findPreferredSummariesByKeys(rewards.values())
                .stream().collect(Collectors.toMap(WarframeOfficialRecordDTO::getBkey, Function.identity()));
        Map<String, Set<String>> resources = new HashMap<>();
        for (WarframeOfficialNameDTO item : warframeOfficialRecordReadService
            .names(WarframeOfficialDataDomain.RESOURCES)) {
            resources.computeIfAbsent(WarframeNameNormalizer.item(item.officialName()), ignored -> new HashSet<>())
                .add(item.bkey());
            resources.computeIfAbsent(WarframeNameNormalizer.item(item.localizedName()), ignored -> new HashSet<>())
                .add(item.bkey());
        }
        for (Map.Entry<String, String> entry : rewards.entrySet()) {
            WarframeOfficialRecordDTO target = labels.get(entry.getValue());
            String name = WarframeNameNormalizer.item(entry.getKey());
            if (target == null || resources.getOrDefault(name, Set.of()).size() == 1
                || !(name.equals(WarframeNameNormalizer.item(target.getOfficialName()))
                    || name.equals(WarframeNameNormalizer.item(target.getLocalizedName()))))
                return false;
        }
        return true;
    }

    /** {@inheritDoc} 写入时要求与正式键大小写一致，避免图片地址失效。 */
    @Override
    public boolean containsKeys(WarframeOfficialDataDomain domain, Set<String> keys) {
        Set<String> adopted = officialRepositoryRegistry.require(domain).findPreferredSummariesByKeys(keys).stream()
            .map(WarframeOfficialRecordDTO::getBkey).collect(Collectors.toSet());
        return adopted.containsAll(keys);
    }

    /** {@inheritDoc} */
    @Override
    public boolean containsRewardGroups(Map<String, Integer> groups) {
        List<WarframeOfficialRecordReadDTO> pools =
            warframeOfficialRecordReadService.recordsByKeys(WarframeOfficialDataDomain.REWARD_POOL, groups.keySet());
        if (pools.size() != groups.size())
            return false;
        for (WarframeOfficialRecordReadDTO record : pools) {
            Integer index = groups.get(record.bkey());
            if (index == null || index < 0 || !(record.data() instanceof OfficialRewardPoolDTO pool)
                || pool.getStages() == null || index >= pool.getStages().size() || pool.getStages().get(index) == null
                || pool.getStages().get(index).isEmpty())
                return false;
        }
        return true;
    }

    /** {@inheritDoc} */
    @Override
    public Map<String, String> rewardPoolNames(Collection<String> keys) {
        Map<String, String> pools = new HashMap<>();
        for (WarframeOfficialRecordReadDTO record : warframeOfficialRecordReadService
            .recordsByKeys(WarframeOfficialDataDomain.DROP_TABLE, keys)) {
            if (record.data() instanceof OfficialDropTableDTO pool && pool.getSourceName() != null
                && pool.getRewards() != null && !pool.getRewards().isEmpty())
                pools.put(record.bkey().toLowerCase(Locale.ROOT), pool.getSourceName());
        }
        return Map.copyOf(pools);
    }

    /**
     * 读取已采纳的星系和节点资料，供引用解析与展示使用。
     *
     * @return 按当前条件筛选或转换后的数据集合。
     */
    @Override
    public List<WarframeOfficialRegionDTO> regions() {
        return warframeOfficialRecordReadService.records(WarframeOfficialDataDomain.REGION).stream().map(record -> {
            OfficialRegionDTO officialRegion = (OfficialRegionDTO)record.data();
            return new WarframeOfficialRegionDTO(record, officialRegion.getSystemName(),
                officialRegion.getZhSystemName(), integer(officialRegion.getSystemIndex()),
                integer(officialRegion.getNodeType()), integer(officialRegion.getMasteryReq()),
                integer(officialRegion.getMinEnemyLevel()), integer(officialRegion.getMaxEnemyLevel()));
        }).toList();
    }

    /**
     * 可选整数精确转换，拒绝悄悄截断小数和超出范围的值。
     *
     * @param value 待校验的精确数值；缺失值保持为空。
     * @return 当前操作计算或读取的数值。
     */
    private static Integer integer(BigDecimal value) {
        return value == null ? null : value.intValueExact();
    }
}
