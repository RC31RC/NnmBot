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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import static com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.MARKET_GUIDANCE_PREFIX;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.MARKET_RANKING_REVISION;
import static com.nnm.bot.warframe.runtime.service.riven.impl.WarframeRivenMarketRanking.DISPLAY_LIMIT;

/** 先从较宽的市场样本选词，再根据其中更高价的挂牌调整前五名次。 */
@Slf4j
@Component
class WarframeRivenMarketGuidance {
    private static final int DIAGNOSTIC_LIMIT = 10;
    private static final String SOURCE = "Warframe Market";

    /** 已计算榜单供命令直接读取。 */
    @Resource
    private WarframeRivenSharedCache warframeRivenSharedCache;
    /** 评估挂牌时效的当前时刻。 */
    @Resource
    private Clock clock;
    /** 提供官方融合配方的社区维护目录。 */
    @Resource
    private WarframeCommunityCatalogService warframeCommunityCatalogService;
    /** 提供随项目发布的 44bananas 售卖候选。 */
    @Resource
    private WarframeRivenSaleHints warframeRivenSaleHints;
    /** 提供挂牌有效期与两个参考源的权重上限。 */
    @Resource
    private WarframeRivenMarketProperties warframeRivenMarketProperties;
    /** 市场样本充足时提供缓存分档，市场资料不足时提供独立的推荐。 */
    @Resource
    private WarframeRivenLensGuidance warframeRivenLensGuidance;

    /**
     * 返回推荐键。
     *
     * @param warframeRivenInsightsQuery 查询
     * @return 对应的推荐键
     */
    String guidanceKey(WarframeRivenInsightsQuery warframeRivenInsightsQuery) {
        // 代表名称是已有缓存键的一部分，同族所有入口均使用同一名称，不合并重复的历史票数。
        return MARKET_GUIDANCE_PREFIX + warframeRivenInsightsQuery.marketSlug() + ":"
            + warframeRivenInsightsQuery.weaponEnglishName();
    }

    /**
     * 返回推荐。
     *
     * @param warframeRivenInsightsQuery 查询
     * @param names 名称集合
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    GuidanceVO guidance(WarframeRivenInsightsQuery warframeRivenInsightsQuery, Map<String, String> names) {
        if (CharSequenceUtil.isBlank(warframeRivenInsightsQuery.marketSlug()))
            return null;
        String slug = warframeRivenInsightsQuery.marketSlug();
        // 核验只影响最终展示，自动榜的历史稳定计算始终读取原始发布结果。
        return warframeRivenSharedCache.reviewed(slug)
            .map(review -> new GuidanceVO(slug, false, review.reviewedAt().toString(),
                display(review.board().positive(), names), display(review.board().negative(), names),
                review.board().notice(), SOURCE))
            .orElseGet(() -> warframeRivenSharedCache
                .latest(guidanceKey(warframeRivenInsightsQuery), WarframeRivenMarketGuidanceDTO.class)
                .map(row -> new GuidanceVO(slug, false, null, display(row.positive(), names),
                    display(row.negative(), names), row.notice(), SOURCE))
                .orElseGet(() -> new GuidanceVO(slug, false, null, List.of(), List.of(), "市场热门词条资料暂缺", SOURCE)));
    }

    /**
     * 生成当前市场榜单并结合最近发布的历史证据。
     *
     * @param day 统计、缓存或查询使用的业务日期
     * @param warframeRivenInsightsQuery 查询
     * @param sample 样本
     * @return Warframe紫卡市场推荐
     */
    WarframeRivenMarketGuidancePublicationDTO calculate(LocalDate day,
        WarframeRivenInsightsQuery warframeRivenInsightsQuery, WarframeRivenMarketSampleDTO sample) {
        String key = guidanceKey(warframeRivenInsightsQuery);
        DailyRanking ranking = calculateDaily(day, warframeRivenInsightsQuery, sample);
        WarframeRivenMarketGuidanceDTO daily = ranking.board();
        // 单轮已完成组合复核。跨日只累计有效新挂牌，不重复累计组合次数。
        WarframeRivenMarketGuidancePublicationDTO previous =
            warframeRivenSharedCache.marketGuidancePublication(key).orElse(null);
        // 逐族切换计分口径。两侧必须一起重建，样本不足时连同旧口径保留，下轮仍有机会重试。
        if (previous != null && (previous.trend() == null
            || !Objects.equals(previous.trend().rankingRevision(), MARKET_RANKING_REVISION))) {
            if (!sample.complete() || sample.listings().size() < WarframeRivenMarketSampler.MIN_LISTINGS
                || daily.positive().size() != DISPLAY_LIMIT || daily.negative().size() != DISPLAY_LIMIT) {
                log.info("紫卡双榜重建等待完整样本 轮次={} 武器={} 高价样本数={} 正面数={} 负面数={}", day, key, sample.listings().size(),
                    daily.positive().size(), daily.negative().size());
                return previous;
            }
            // 复用首轮计分。只有分片认领校验通过且原子发布成功，Redis 中的重建标记才会生效。
            previous = null;
            log.info("紫卡按本轮挂牌重建双榜及稳定分数 轮次={} 武器={} 计分口径={}", day, key, MARKET_RANKING_REVISION);
        }
        WarframeRivenMarketGuidancePublicationDTO stable =
            WarframeRivenMarketStability.update(day, previous, daily, sample.listings(), ranking.polarityFactors());
        // 发布后会回收挂牌。每轮保留有限的候选顺序，榜单不变时也能追踪榜外词条。
        List<String> selected = stable.guidance().positive();
        if (log.isInfoEnabled() && (!daily.positive().isEmpty() || !daily.negative().isEmpty())) {
            List<Long> counts = selected.stream()
                .map(code -> sample.listings().stream().filter(listing -> listing.positive().contains(code)).count())
                .toList();
            log.info(
                "紫卡热门复核 轮次={} 武器={} 单轮正面={} 单轮负面={} 主流组合覆盖={} 复核正面={} 复核负面={}"
                    + " 复核正面挂牌数={} 高价样本数={} 正面折算系数={} 正面基础榜(高价挂牌数/基础分)={}",
                day, key, diagnosticCodes(daily.positive(), ranking.positive()),
                diagnosticCodes(daily.negative(), ranking.negative()), ranking.recurring(), selected,
                stable.guidance().negative(), counts, sample.listings().size(), ranking.polarityFactors(),
                positiveDiagnostics(ranking.positive()));
        }
        return stable;
    }

    /** 按入榜复核前的顺序记录正面前十，保留末席分差和实际挂牌数，不保存单笔报价。 */
    static List<String> positiveDiagnostics(List<StatScore> ranked) {
        return ranked.stream().limit(DIAGNOSTIC_LIMIT)
            .map(stat -> String.format(Locale.ROOT, "%s=%d/%.6f", stat.code(), stat.count(), stat.score())).toList();
    }

    /** 诊断先列出真实入选项，再按基础评分补足榜外候选。补充项不参与跨日复核。 */
    static List<String> diagnosticCodes(List<String> selected, List<StatScore> ranked) {
        return Stream.concat(selected.stream(), ranked.stream().map(StatScore::code)).distinct().limit(DIAGNOSTIC_LIMIT)
            .toList();
    }

    /** 仅在当次计算内保留原始候选顺序，缓存和发布只使用前五榜单。 */
    private record DailyRanking(WarframeRivenMarketGuidanceDTO board, List<StatScore> positive,
        List<StatScore> negative, Map<String, Double> polarityFactors, Map<String, Integer> recurring) {
    }

    /** 用本轮高价挂牌、同配置价差和参考分档计算候选，主流组合只辅助相近候选。 */
    private DailyRanking calculateDaily(LocalDate day, WarframeRivenInsightsQuery warframeRivenInsightsQuery,
        WarframeRivenMarketSampleDTO sample) {
        String slug = warframeRivenInsightsQuery.marketSlug();
        if (sample.listings().size() < WarframeRivenMarketSampler.MIN_LISTINGS)
            return new DailyRanking(new WarframeRivenMarketGuidanceDTO(List.of(), List.of(), "本次高价挂牌样本不足"), List.of(),
                List.of(), Map.of(), Map.of());
        List<WarframeRivenMarketListingDTO> base = sample.listings();

        Set<String> hints = warframeRivenSaleHints.forWeapon(slug);
        Evidence reference = warframeRivenLensGuidance.marketEvidence(day, warframeRivenInsightsQuery);
        double saleHintMaxWeight = warframeRivenMarketProperties.getSaleHintMaxWeight();
        Map<String, Double> factors = WarframeRivenMarketRanking.polarityFactors(base);
        // 依赖搭配的额外加分只影响单轮选词，跨日复核仍然只使用词条自身的正负分歧。
        List<StatScore> positive = WarframeRivenMarketRanking.positive(sample, hints, saleHintMaxWeight, factors);
        WarframeRivenMarketConsensus consensus =
            WarframeRivenMarketConsensus.observe(sample.allListings(), factors.keySet());
        List<RivenSpliceDTO> recipes = warframeCommunityCatalogService.rivenSplices();
        List<StatScore> shortlist =
            WarframeRivenMarketFusionEvidence.shortlist(warframeRivenInsightsQuery.statType(), positive, hints, recipes,
                base, reference.fusionTiers(), warframeRivenMarketProperties.getFusionAdmissionPremiumRatio());
        boolean admittedFusion = !shortlist.equals(positive.stream().limit(DISPLAY_LIMIT).toList());
        List<WarframeRivenMarketListingDTO> reorderListings = sample.reorderListings();
        List<StatScore> reviewed = WarframeRivenMarketAdmission.review(positive, shortlist, sample, reorderListings,
            consensus, hints, reference, saleHintMaxWeight);
        if (reviewed.equals(shortlist)) {
            reviewed = WarframeRivenMarketFusionEvidence.admitSupportedStrongFusion(
                warframeRivenInsightsQuery.statType(), positive, shortlist, recipes, reorderListings, hints, reference);
            admittedFusion |= !reviewed.equals(shortlist);
        }
        reviewed = WarframeRivenMarketAdmission.reviewCloseCandidates(positive, reviewed, reorderListings, consensus);
        Instant observedAt = clock.instant();
        shortlist = WarframeRivenMarketOrder.reorder(reviewed, reorderListings, observedAt, reference,
            warframeRivenMarketProperties.getLensMaxWeight(), consensus);
        shortlist = WarframeRivenMarketOrder.reviewTail(shortlist, sample, observedAt, reference,
            warframeRivenMarketProperties.getFusionAdmissionPremiumRatio(), consensus);
        List<StatScore> negative = WarframeRivenMarketRanking.negative(reorderListings, reference.negativeTiers(),
            warframeRivenMarketProperties.getNegativeLayoutWeight(),
            warframeRivenMarketProperties.getNegativePriceWeight(),
            warframeRivenMarketProperties.getNegativeLensMaxWeight());
        boolean usesReference = shortlist.stream().map(row -> reference.tiers().get(row.code()))
            .filter(Objects::nonNull).distinct().limit(2).count() >= 2
            || negative.stream().limit(DISPLAY_LIMIT)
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
        WarframeRivenMarketGuidanceDTO board =
            new WarframeRivenMarketGuidanceDTO(shortlist.stream().limit(DISPLAY_LIMIT).map(StatScore::code).toList(),
                negative.stream().limit(DISPLAY_LIMIT).map(StatScore::code).toList(), notice);
        return new DailyRanking(board, positive, negative, factors, consensus.recurring());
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
