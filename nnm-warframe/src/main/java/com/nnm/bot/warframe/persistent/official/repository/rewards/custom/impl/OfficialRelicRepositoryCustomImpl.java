package com.nnm.bot.warframe.persistent.official.repository.rewards.custom.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.normalization.WarframeRelicName;
import com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.MaintenanceType;
import com.nnm.bot.warframe.persistent.official.constant.OfficialQueryAliases;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.WarframeRelicSourceDTO;
import com.nnm.bot.warframe.persistent.official.pojo.entity.rewards.QOfficialRelicLocationsItems;
import com.nnm.bot.warframe.persistent.official.pojo.entity.rewards.QOfficialRelicRoot;
import com.nnm.bot.warframe.persistent.official.pojo.entity.rewards.QOfficialRelicStatesEntries;
import com.nnm.bot.warframe.persistent.official.pojo.entity.rewards.QOfficialRelicStatesEntriesRewardsItems;
import com.nnm.bot.warframe.persistent.official.repository.rewards.custom.OfficialRelicRepositoryCustom;
import com.querydsl.core.Tuple;
import com.querydsl.core.types.Expression;
import com.querydsl.core.types.Projections;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.CaseBuilder;
import com.querydsl.core.types.dsl.NumberExpression;
import com.querydsl.jpa.JPAExpressions;
import com.querydsl.jpa.impl.JPAQueryFactory;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

import static com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.METADATA_BKEY;

/** 跨遗物、状态、奖励三级且含覆盖排除子查询，按需启用 QueryDSL。 */
public class OfficialRelicRepositoryCustomImpl implements OfficialRelicRepositoryCustom {

    @PersistenceContext
    private EntityManager entityManager;

    /**
     * 从本地遗物主表筛出可能匹配名称、奖励或获取地点的优先记录。
     *
     * @param keyword 命令查询词；为空时返回全部启用的优先遗物主记录。
     * @return 已按自维护优先规则排除被覆盖官方记录的主键列表。
     */
    @Override
    public List<Long> findPreferredRelicIds(String keyword) {
        QOfficialRelicRoot root = QOfficialRelicRoot.officialRelicRoot;
        QOfficialRelicRoot self = new QOfficialRelicRoot(OfficialQueryAliases.SELF_MAINTAINED_RELIC_ROOT);
        QOfficialRelicStatesEntries state = QOfficialRelicStatesEntries.officialRelicStatesEntries;
        QOfficialRelicStatesEntriesRewardsItems reward =
            QOfficialRelicStatesEntriesRewardsItems.officialRelicStatesEntriesRewardsItems;
        QOfficialRelicLocationsItems location = QOfficialRelicLocationsItems.officialRelicLocationsItems;

        BooleanExpression preferred = preferred(root, self);
        BooleanExpression predicate = root.enabled.isTrue().and(root.bkey.ne(METADATA_BKEY)).and(preferred);

        WarframeRelicName exactRelic = WarframeRelicName.from(keyword).orElse(null);
        if (exactRelic != null) {
            predicate = predicate.and(root.officialName.equalsIgnoreCase(exactRelic.english())
                .or(root.nameEn.equalsIgnoreCase(exactRelic.english()))
                .or(root.localizedName.equalsIgnoreCase(exactRelic.chinese()))
                .or(root.nameZh.equalsIgnoreCase(exactRelic.chinese())));
        } else if (CharSequenceUtil.isNotBlank(keyword)) {
            String queryText = CharSequenceUtil.trim(keyword).toLowerCase(Locale.ROOT);
            BooleanExpression rootMatch =
                root.bkey.containsIgnoreCase(queryText).or(root.officialName.containsIgnoreCase(queryText))
                    .or(root.localizedName.containsIgnoreCase(queryText)).or(root.name.containsIgnoreCase(queryText))
                    .or(root.nameEn.containsIgnoreCase(queryText)).or(root.nameZh.containsIgnoreCase(queryText));
            BooleanExpression rewardMatch =
                JPAExpressions.selectOne().from(state).join(reward).on(reward.bkey.eq(state.id))
                    .where(state.bkey.eq(root.id)
                        .and(reward.itemUniqueName.containsIgnoreCase(queryText)
                            .or(reward.itemName.containsIgnoreCase(queryText))
                            .or(reward.itemNameEn.containsIgnoreCase(queryText))
                            .or(reward.itemNameZh.containsIgnoreCase(queryText))
                            .or(reward.rewardName.containsIgnoreCase(queryText))))
                    .exists();
            BooleanExpression locationMatch = JPAExpressions.selectOne().from(location)
                .where(location.bkey.eq(root.id).and(
                    location.source.containsIgnoreCase(queryText).or(location.sourceZh.containsIgnoreCase(queryText))))
                .exists();
            predicate = predicate.and(rootMatch.or(rewardMatch).or(locationMatch));
        }

        return new JPAQueryFactory(entityManager).select(root.id).distinct().from(root).where(predicate)
            .orderBy(root.id.asc()).fetch();
    }

    /** 直接投影根与奖励字段，不加载完整关系树。精炼概率不参与去重，来源优先级与遗物详情相同。 */
    @Override
    public List<WarframeRelicSourceDTO> findRewardSources(List<String> terms) {
        if (terms.isEmpty())
            return List.of();
        QOfficialRelicRoot root = QOfficialRelicRoot.officialRelicRoot;
        QOfficialRelicRoot self = new QOfficialRelicRoot(OfficialQueryAliases.SELF_MAINTAINED_RELIC_ROOT);
        QOfficialRelicStatesEntries state = QOfficialRelicStatesEntries.officialRelicStatesEntries;
        QOfficialRelicStatesEntriesRewardsItems reward =
            QOfficialRelicStatesEntriesRewardsItems.officialRelicStatesEntriesRewardsItems;
        BooleanExpression predicate = root.enabled.isTrue().and(root.bkey.ne(METADATA_BKEY)).and(preferred(root, self));
        predicate = predicate.and(matchesReward(reward, terms));
        return new JPAQueryFactory(entityManager)
            .select(Projections.constructor(WarframeRelicSourceDTO.class, root.id,
                root.localizedName.coalesce(root.nameZh, root.nameEn, root.officialName, root.name),
                reward.itemUniqueName,
                reward.itemNameZh.coalesce(reward.itemNameEn, reward.itemName, reward.rewardName), reward.itemIconUrl,
                reward.rarity, state.vaultedAt))
            .distinct().from(root).join(state).on(state.bkey.eq(root.id)).join(reward).on(reward.bkey.eq(state.id))
            .where(predicate).orderBy(root.id.asc()).fetch();
    }

    /** 对每个候选分别聚合是否存在来源。一条奖励可能同时满足两个名称，不能按首个命中裁决。 */
    @Override
    public List<String> findRewardTargets(List<String> candidates) {
        if (candidates.isEmpty())
            return List.of();
        QOfficialRelicRoot root = QOfficialRelicRoot.officialRelicRoot;
        QOfficialRelicRoot self = new QOfficialRelicRoot(OfficialQueryAliases.SELF_MAINTAINED_RELIC_ROOT);
        QOfficialRelicStatesEntries state = QOfficialRelicStatesEntries.officialRelicStatesEntries;
        QOfficialRelicStatesEntriesRewardsItems reward =
            QOfficialRelicStatesEntriesRewardsItems.officialRelicStatesEntriesRewardsItems;
        List<NumberExpression<Integer>> flags = candidates.stream()
            .map(candidate -> matchesReward(reward, Arrays.asList(candidate.strip().split("(?U)\\s+"))))
            .map(predicate -> new CaseBuilder().when(predicate).then(1).otherwise(0).max()).toList();
        Tuple row = new JPAQueryFactory(entityManager).select(flags.toArray(Expression<?>[]::new)).from(root)
            .join(state).on(state.bkey.eq(root.id)).join(reward).on(reward.bkey.eq(state.id))
            .where(root.enabled.isTrue(), root.bkey.ne(METADATA_BKEY), preferred(root, self)).fetchOne();
        if (row == null)
            return List.of();
        return IntStream.range(0, candidates.size()).filter(i -> Integer.valueOf(1).equals(row.get(flags.get(i))))
            .mapToObj(candidates::get).toList();
    }

    /** 反查和候选验证共用同一行上的中英文名称条件，不能把不同奖励的部件拼在一起。 */
    private static BooleanExpression matchesReward(QOfficialRelicStatesEntriesRewardsItems reward, List<String> terms) {
        return terms.stream()
            .map(term -> reward.itemNameZh.containsIgnoreCase(term).or(reward.itemNameEn.containsIgnoreCase(term))
                .or(reward.itemName.containsIgnoreCase(term).and(reward.itemName.startsWith("/").not()))
                .or(reward.rewardName.containsIgnoreCase(term).and(reward.rewardName.startsWith("/").not())))
            .reduce(BooleanExpression::and).orElseThrow();
    }

    /**
     * 返回优先采用的。
     *
     * @param root 根记录
     * @param self {@code self}
     * @return 布尔表达式
     */
    private static BooleanExpression preferred(QOfficialRelicRoot root, QOfficialRelicRoot self) {
        return root.maintenanceType.eq(MaintenanceType.SELF_MAINTAINED)
            .or(JPAExpressions.selectOne().from(self)
                .where(self.bkey.lower().eq(root.bkey.lower())
                    .and(self.maintenanceType.eq(MaintenanceType.SELF_MAINTAINED)).and(self.enabled.isTrue()))
                .notExists());
    }

}
