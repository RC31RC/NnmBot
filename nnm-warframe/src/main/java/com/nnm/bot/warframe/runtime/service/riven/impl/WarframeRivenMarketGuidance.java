package com.nnm.bot.warframe.runtime.service.riven.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityRecordDTO.RivenSpliceDTO;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.runtime.cache.WarframeRivenSharedCache;
import com.nnm.bot.warframe.runtime.config.riven.WarframeRivenMarketProperties;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketGuidanceDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketGuidancePublicationDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketListingDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketSampleDTO;
import com.nnm.bot.warframe.runtime.pojo.query.riven.WarframeRivenInsightsQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.GuidanceVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.RankedStatVO;
import com.nnm.bot.warframe.runtime.service.riven.impl.WarframeRivenLensGuidance.Evidence;
import com.nnm.bot.warframe.runtime.service.riven.impl.WarframeRivenMarketRanking.StatScore;
import jakarta.annotation.Resource;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Component;

/** 先从较宽的市场样本选词，再根据其中更高价的挂牌调整前五名次。 */
@Component
class WarframeRivenMarketGuidance {
    private static final String GUIDANCE_KEY = "market-guidance-v2:";
    private static final String SOURCE = "Warframe Market";

    /** 已计算榜单供命令直接读取。 */
    @Resource
    private WarframeRivenSharedCache warframeRivenSharedCache;
    /** 评估挂牌时效的当前时刻。 */
    @Resource
    private Clock clock;
    /** 提供官方融合配方的社区维护目录。 */
    @Resource
    private WarframeCommunityCatalogService communityCatalog;
    /** 提供随项目发布的 44bananas 售卖候选。 */
    @Resource
    private WarframeRivenSaleHints saleHints;
    /** 提供挂牌有效期与两个参考源的权重上限。 */
    @Resource
    private WarframeRivenMarketProperties warframeRivenMarketProperties;
    /** 市场样本充足时提供缓存分档，市场资料不足时提供独立的推荐。 */
    @Resource
    private WarframeRivenLensGuidance lensGuidance;

    /**
     * 返回推荐键。
     *
     * @param query 查询
     * @return 对应的推荐键
     */
    String guidanceKey(WarframeRivenInsightsQuery query) {
        String target = CharSequenceUtil.blankToDefault(query.recommendationVariantNameEn(), query.weaponEnglishName());
        return GUIDANCE_KEY + query.marketSlug() + ":" + target;
    }

    /**
     * 返回推荐。
     *
     * @param query 查询
     * @param names 名称集合
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    GuidanceVO guidance(WarframeRivenInsightsQuery query, Map<String, String> names) {
        if (CharSequenceUtil.isBlank(query.marketSlug()))
            return null;
        return warframeRivenSharedCache.latest(guidanceKey(query), WarframeRivenMarketGuidanceDTO.class)
            .map(row -> new GuidanceVO(query.marketSlug(), false, null, display(row.positive(), names),
                display(row.negative(), names), List.of(), row.notice(), SOURCE))
            .orElseGet(() -> new GuidanceVO(query.marketSlug(), false, null, List.of(), List.of(), List.of(),
                "市场热门词条资料暂缺", SOURCE));
    }

    /**
     * 生成当前市场榜单并结合最近发布的历史证据。
     *
     * @param day 统计、缓存或查询使用的业务日期
     * @param query 查询
     * @param sample 样本
     * @return Warframe紫卡市场推荐
     */
    WarframeRivenMarketGuidancePublicationDTO calculate(LocalDate day, WarframeRivenInsightsQuery query,
        WarframeRivenMarketSampleDTO sample) {
        WarframeRivenMarketGuidanceDTO daily = calculateDaily(day, query, sample);
        WarframeRivenMarketGuidancePublicationDTO previous =
            warframeRivenSharedCache.marketGuidancePublication(guidanceKey(query)).orElse(null);
        WarframeRivenMarketGuidancePublicationDTO stable =
            WarframeRivenMarketStability.update(day, previous, daily, sample.listings());
        List<String> combination = WarframeRivenMarketRanking.recurrentPositiveCombination(sample.allListings());
        if (combination.isEmpty())
            return stable;
        // 价格分位用于其余名次。全量样本支持的三词组合可直接进入榜首，避免被高价切样和历史单词频率分散。
        WarframeRivenMarketGuidanceDTO guidance = stable.guidance();
        LinkedHashSet<String> positive = new LinkedHashSet<>(combination);
        positive.addAll(guidance.positive());
        return new WarframeRivenMarketGuidancePublicationDTO(new WarframeRivenMarketGuidanceDTO(
            positive.stream().limit(WarframeRivenMarketRanking.DISPLAY_LIMIT).toList(), guidance.negative(),
            guidance.notice()), stable.trend());
    }

    /** 用本轮高价挂牌、同配置价差和参考分档计算单轮候选。 */
    private WarframeRivenMarketGuidanceDTO calculateDaily(LocalDate day, WarframeRivenInsightsQuery query,
        WarframeRivenMarketSampleDTO sample) {
        String slug = query.marketSlug();
        if (sample.listings().size() < WarframeRivenMarketSampler.MIN_LISTINGS)
            return new WarframeRivenMarketGuidanceDTO(List.of(), List.of(), "本次高价挂牌样本不足");
        List<WarframeRivenMarketListingDTO> base = sample.listings();

        Set<String> hints = saleHints.forWeapon(slug);
        Evidence reference = lensGuidance.marketEvidence(day, query);
        List<StatScore> positive =
            WarframeRivenMarketRanking.positive(base, hints, warframeRivenMarketProperties.getSaleHintMaxWeight());
        List<RivenSpliceDTO> recipes = communityCatalog.rivenSplices();
        List<StatScore> shortlist = WarframeRivenMarketFusionEvidence.shortlist(query.statType(), positive, hints,
            recipes, base, reference.fusionTiers(), warframeRivenMarketProperties.getFusionAdmissionPremiumRatio());
        boolean admittedFusion =
            !shortlist.equals(positive.stream().limit(WarframeRivenMarketRanking.DISPLAY_LIMIT).toList());
        List<WarframeRivenMarketListingDTO> reorderListings = sample.reorderListings();
        List<StatScore> reviewed = WarframeRivenMarketAdmission.review(positive, shortlist, base, reorderListings,
            hints, reference, warframeRivenMarketProperties.getSaleHintMaxWeight());
        if (reviewed.equals(shortlist)) {
            reviewed = WarframeRivenMarketFusionEvidence.admitSupportedStrongFusion(query.statType(), positive,
                shortlist, recipes, reorderListings, hints, reference);
            admittedFusion |= !reviewed.equals(shortlist);
        }
        Instant observedAt = clock.instant();
        shortlist = WarframeRivenMarketOrder.reorder(reviewed, reorderListings, observedAt, reference,
            warframeRivenMarketProperties.getLensMaxWeight());
        shortlist = WarframeRivenMarketOrder.reviewTail(shortlist, sample, observedAt, reference,
            warframeRivenMarketProperties.getFusionAdmissionPremiumRatio());
        List<StatScore> negative = WarframeRivenMarketRanking.negative(reorderListings, reference.negativeTiers(),
            warframeRivenMarketProperties.getNegativeLayoutWeight(),
            warframeRivenMarketProperties.getNegativePriceWeight(),
            warframeRivenMarketProperties.getNegativeLensMaxWeight());
        boolean usesReference = shortlist.stream().map(row -> reference.tiers().get(row.code()))
            .filter(Objects::nonNull).distinct().limit(2).count() >= 2
            || negative.stream().limit(WarframeRivenMarketRanking.DISPLAY_LIMIT)
                .anyMatch(row -> reference.negativeTiers().containsKey(row.code()));
        String notice = "近 %d 天挂牌 · %d 白金起 · %d 单".formatted(warframeRivenMarketProperties.getListingAge().toDays(),
            sample.priceFloor(), base.size());
        if (sample.reorderPriceFloor() > sample.priceFloor())
            notice += " · 高价重排 %d 白金起 · %d 单".formatted(sample.reorderPriceFloor(), reorderListings.size());
        if (admittedFusion) {
            notice += " · 融合候选有挂牌佐证";
        }
        if (usesReference)
            notice += " · RivenLens 分档参考（" + CharSequenceUtil.blankToDefault(reference.weapon(), "已确认武器") + "）";
        return new WarframeRivenMarketGuidanceDTO(
            shortlist.stream().limit(WarframeRivenMarketRanking.DISPLAY_LIMIT).map(StatScore::code).toList(),
            negative.stream().limit(WarframeRivenMarketRanking.DISPLAY_LIMIT).map(StatScore::code).toList(), notice);
    }

    /**
     * 返回符合当前条件的展示集合。
     *
     * @param stats 属性集合
     * @param names 名称集合
     * @return 匹配到的排序后的属性VO列表
     */
    private static List<RankedStatVO> display(List<String> stats, Map<String, String> names) {
        List<RankedStatVO> rows = new ArrayList<>();
        stats.forEach(code -> rows.add(new RankedStatVO(rows.size() + 1, code, names.getOrDefault(code, code))));
        return List.copyOf(rows);
    }
}
