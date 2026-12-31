package com.nnm.bot.warframe.runtime.service.riven.impl;

import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketGuidancePublicationDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketListingDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketReportDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketReportDTO.AttributeDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketReportDTO.CombinationDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketReportDTO.StatisticsDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketSampleDTO;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

/** 排名结束后复用已去重的样本，统计仅供核验，不能回流到评分或影响采样。 */
final class WarframeRivenMarketStatistics {
    private static final int CORE_SIZE = 3;
    private static final int PAIR_SIZE = 2;

    private static final int MIN_REPEATED_LISTINGS = 2;

    private WarframeRivenMarketStatistics() {}

    /** 正正组合按编码排序避免重复，正负组合保留方向。 */
    private record Pair(String first, String second, boolean secondNegative) {
    }

    /** 只汇总重复的非核心组合或与负核心同现的组合，供调查特殊用途，不用于加分。 */
    private static List<CombinationDTO> combinations(WarframeRivenMarketSampleDTO sample, List<String> core) {
        Map<Pair, List<WarframeRivenMarketListingDTO>> groups = new HashMap<>();
        for (WarframeRivenMarketListingDTO offer : sample.allListings()) {
            List<String> candidates = offer.positive().stream().filter(code -> !core.contains(code)).sorted().toList();
            for (int i = 0; i < candidates.size(); i++) {
                String first = candidates.get(i);
                for (int j = i + 1; j < candidates.size(); j++)
                    groups.computeIfAbsent(new Pair(first, candidates.get(j), false), ignored -> new ArrayList<>())
                        .add(offer);
                for (String negative : offer.negative())
                    if (core.contains(negative))
                        groups.computeIfAbsent(new Pair(first, negative, true), ignored -> new ArrayList<>())
                            .add(offer);
            }
        }
        List<CombinationDTO> combinations = new ArrayList<>();
        groups.forEach((pair, offers) -> {
            if (offers.size() < MIN_REPEATED_LISTINGS)
                return;
            Set<Long> sellers = new HashSet<>();
            int high = 0;
            for (WarframeRivenMarketListingDTO offer : offers) {
                if (offer.sellerFingerprint() != null)
                    sellers.add(offer.sellerFingerprint());
                if (offer.price() >= sample.priceFloor())
                    high++;
            }
            combinations.add(new CombinationDTO(pair.first(), pair.second(), pair.secondNegative(), offers.size(),
                sellers.size(), high));
        });
        combinations
            .sort(Comparator.comparingInt(CombinationDTO::listings).reversed().thenComparing(CombinationDTO::first)
                .thenComparing(CombinationDTO::second).thenComparing(CombinationDTO::secondNegative));
        return List.copyOf(combinations);
    }

    /** 原始挂牌随发布回收，只留下与原榜同时生效的汇总，缺少卖家身份时仍保留有效报价。 */
    static WarframeRivenMarketReportDTO summarize(WarframeRivenMarketGuidancePublicationDTO publication,
        WarframeRivenMarketSampleDTO sample) {
        List<WarframeRivenMarketListingDTO> listings = sample.allListings();
        List<String> core = publication.guidance().positive().stream().limit(CORE_SIZE).toList();
        Set<Long> sellers = new HashSet<>();
        int missing = 0;
        for (WarframeRivenMarketListingDTO listing : listings) {
            if (listing.sellerFingerprint() == null)
                missing++;
            else
                sellers.add(listing.sellerFingerprint());
        }
        StatisticsDTO statistics = new StatisticsDTO(listings.size(), sellers.size(), missing, sample.priceFloor(),
            sample.listings().size(), core, summarizeSide(sample, core, WarframeRivenMarketListingDTO::positive),
            summarizeSide(sample, core, WarframeRivenMarketListingDTO::negative), combinations(sample, core));
        return new WarframeRivenMarketReportDTO(publication, statistics);
    }

    /** 同一挂牌每个词条只计一次。比较正面搭配时排除词条本身，避免前三天然多算一次。 */
    private static Map<String, AttributeDTO> summarizeSide(WarframeRivenMarketSampleDTO sample, List<String> core,
        Function<WarframeRivenMarketListingDTO, Set<String>> attributes) {
        Map<String, List<WarframeRivenMarketListingDTO>> groups = new TreeMap<>();
        for (WarframeRivenMarketListingDTO listing : sample.allListings())
            for (String code : attributes.apply(listing))
                groups.computeIfAbsent(code, ignored -> new ArrayList<>()).add(listing);
        Map<String, AttributeDTO> statistics = new TreeMap<>();
        groups.forEach((code, offers) -> {
            Set<Long> sellers = new HashSet<>();
            int missing = 0;
            int high = 0;
            int paired = 0;
            for (WarframeRivenMarketListingDTO offer : offers) {
                if (offer.sellerFingerprint() == null)
                    missing++;
                else
                    sellers.add(offer.sellerFingerprint());
                if (offer.price() >= sample.priceFloor())
                    high++;
                if (core.stream().filter(stat -> !stat.equals(code) && offer.positive().contains(stat))
                    .count() >= PAIR_SIZE)
                    paired++;
            }
            double median = WarframeRivenMarketPriceGroups
                .medianSorted(offers.stream().map(offer -> (double)offer.price()).sorted().toList());
            statistics.put(code, new AttributeDTO(offers.size(), sellers.size(), missing, median, high, paired));
        });
        return statistics;
    }
}
