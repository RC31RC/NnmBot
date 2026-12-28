package com.nnm.bot.warframe.runtime.service.riven.impl;

import cn.hutool.core.util.HashUtil;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketGuidanceDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketGuidancePublicationDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketGuidancePublicationDTO.ChallengeDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketGuidancePublicationDTO.EvidenceDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketGuidancePublicationDTO.SideDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketGuidancePublicationDTO.TrendDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketListingDTO;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

import static com.nnm.bot.warframe.runtime.service.riven.impl.WarframeRivenMarketRanking.DISPLAY_LIMIT;

/** 用新增市场证据更新历史支持率，避免同一批挂牌每日重复计票。 */
final class WarframeRivenMarketStability {
    private static final double SCORE_HALF_LIFE_DAYS = 7;
    private static final double SCORE_LEAD_REQUIRED = .05;
    private static final double MIN_RETAINED_SCORE = .005;
    private static final int REQUIRED_CONFIRMATIONS = 3;
    private static final int MIN_EVIDENCE_OFFERS = 3;
    private static final double QUOTE_BAND_RATIO = 1.08;
    private static final int MIN_QUOTE_BAND_CHANGE = 2;
    private static final EvidenceDTO NO_EVIDENCE = new EvidenceDTO(0, Map.of(), Map.of());

    /** 仅用于一次后台估算。 */
    private WarframeRivenMarketStability() {}

    /** 合并本轮快照和历史。证据不足时保留最近榜单，出榜与续算状态一起返回。 */
    static WarframeRivenMarketGuidancePublicationDTO update(LocalDate day,
        WarframeRivenMarketGuidancePublicationDTO previous, WarframeRivenMarketGuidanceDTO daily,
        List<WarframeRivenMarketListingDTO> listings, Map<String, Double> polarityFactors) {
        WarframeRivenMarketGuidanceDTO oldBoard = previous == null ? null : previous.guidance();
        TrendDTO oldTrend = previous == null ? null : previous.trend();
        if (listings.size() < WarframeRivenMarketSampler.MIN_LISTINGS
            || daily.positive().isEmpty() && daily.negative().isEmpty()) {
            return previous == null ? new WarframeRivenMarketGuidancePublicationDTO(daily, null) : previous;
        }
        if (oldTrend == null) {
            WarframeRivenMarketGuidanceDTO initial =
                oldBoard == null || oldBoard.positive().isEmpty() && oldBoard.negative().isEmpty() ? daily : oldBoard;
            Observation observation = observe(listings, Instant.MIN, Map.of());
            TrendDTO initialTrend = new TrendDTO(observation.latestCreatedAt(), observation.quoteBands(), NO_EVIDENCE,
                day, seed(listings, WarframeRivenMarketListingDTO::positive),
                seed(listings, WarframeRivenMarketListingDTO::negative));
            return new WarframeRivenMarketGuidancePublicationDTO(initial, initialTrend);
        }

        Observation observation = observe(listings, oldTrend.latestCreatedAt(), oldTrend.quoteBands());
        List<WarframeRivenMarketListingDTO> novel = observation.novel();
        EvidenceDTO pending = new EvidenceDTO(oldTrend.pending().offers() + novel.size(),
            counts(oldTrend.pending().positive(), novel, WarframeRivenMarketListingDTO::positive),
            counts(oldTrend.pending().negative(), novel, WarframeRivenMarketListingDTO::negative));
        if (pending.offers() < MIN_EVIDENCE_OFFERS || !day.isAfter(oldTrend.scoredOn())) {
            TrendDTO collecting = new TrendDTO(observation.latestCreatedAt(), observation.quoteBands(), pending,
                oldTrend.scoredOn(), oldTrend.positive(), oldTrend.negative());
            return new WarframeRivenMarketGuidancePublicationDTO(oldBoard, collecting);
        }
        double elapsed = ChronoUnit.DAYS.between(oldTrend.scoredOn(), day);
        double weight = 1 - Math.pow(.5, elapsed / SCORE_HALF_LIFE_DAYS);
        RankedSide positive = advance(oldBoard.positive(), daily.positive(), oldTrend.positive(), pending.positive(),
            pending.offers(), weight, polarityFactors);
        RankedSide negative = advance(oldBoard.negative(), daily.negative(), oldTrend.negative(), pending.negative(),
            pending.offers(), weight, Map.of());
        WarframeRivenMarketGuidanceDTO stable =
            new WarframeRivenMarketGuidanceDTO(positive.order(), negative.order(), daily.notice() + " · 跨日稳定榜");
        TrendDTO updated = new TrendDTO(observation.latestCreatedAt(), observation.quoteBands(), NO_EVIDENCE, day,
            positive.state(), negative.state());
        return new WarframeRivenMarketGuidancePublicationDTO(stable, updated);
    }

    /**
     * 已完成正常采样计票后，只调整指定轮次的正面展示。原正面换位确认基于旧名次，换榜后不再适用。 原始分数、水位、待累计证据及负面榜与正常更新完全一致。
     */
    static WarframeRivenMarketGuidancePublicationDTO
        adoptDailyPositive(WarframeRivenMarketGuidancePublicationDTO stable, WarframeRivenMarketGuidanceDTO daily) {
        TrendDTO trend = stable.trend();
        SideDTO positive = new SideDTO(trend.positive().scores(), null);
        TrendDTO reordered = new TrendDTO(trend.latestCreatedAt(), trend.quoteBands(), trend.pending(),
            trend.scoredOn(), positive, trend.negative());
        WarframeRivenMarketGuidanceDTO board = new WarframeRivenMarketGuidanceDTO(daily.positive(),
            stable.guidance().negative(), daily.notice() + " · 正面采用本轮排序");
        return new WarframeRivenMarketGuidancePublicationDTO(board, reordered);
    }

    /** 首轮与后续批次使用相同的挂牌分母。保留榜外词条的证据，不用展示名次推断支持率。 */
    private static SideDTO seed(List<WarframeRivenMarketListingDTO> listings,
        Function<WarframeRivenMarketListingDTO, ? extends Iterable<String>> stats) {
        Map<String, Double> scores = new HashMap<>();
        counts(Map.of(), listings, stats).forEach((code, count) -> scores.put(code, (double)count / listings.size()));
        return new SideDTO(scores, null);
    }

    /** 仅计新建挂牌和相对上次计入时有明显报价变化的挂牌。 */
    private static Observation observe(List<WarframeRivenMarketListingDTO> listings, Instant watermark,
        Map<Long, Integer> previousBands) {
        List<WarframeRivenMarketListingDTO> novel = new ArrayList<>();
        Map<Long, Integer> bands = new HashMap<>();
        Instant newest = watermark;
        for (WarframeRivenMarketListingDTO listing : listings) {
            long fingerprint = HashUtil.murmur64(listing.id().getBytes(StandardCharsets.UTF_8));
            int band = (int)Math.floor(Math.log(listing.price()) / Math.log(QUOTE_BAND_RATIO));
            Integer previousBand = previousBands.get(fingerprint);
            boolean createdSinceLastSnapshot = previousBand == null && listing.createdAt().isAfter(watermark);
            boolean materiallyRepriced = previousBand != null && Math.abs(band - previousBand) >= MIN_QUOTE_BAND_CHANGE;
            if (createdSinceLastSnapshot || materiallyRepriced)
                novel.add(listing);
            bands.put(fingerprint, previousBand == null || materiallyRepriced ? band : previousBand);
            if (listing.createdAt().isAfter(newest))
                newest = listing.createdAt();
        }
        return new Observation(newest, bands, novel);
    }

    /** 新证据在达到最小样本量之前可以跨日累积，每个挂牌词条只在计入时贡献一次。 */
    private static Map<String, Integer> counts(Map<String, Integer> pending, List<WarframeRivenMarketListingDTO> novel,
        Function<WarframeRivenMarketListingDTO, ? extends Iterable<String>> stats) {
        Map<String, Integer> counts = new HashMap<>(pending);
        for (WarframeRivenMarketListingDTO listing : novel)
            for (String code : stats.apply(listing))
                counts.merge(code, 1, Integer::sum);
        return counts;
    }

    /** 每个达到样本门槛的日期推进一次得分，并检查最前面的明显换位。 */
    private static RankedSide advance(List<String> published, List<String> eligible, SideDTO prior,
        Map<String, Integer> counts, int offers, double weight, Map<String, Double> factors) {
        Map<String, Double> scores = new HashMap<>();
        prior.scores().forEach((code, score) -> scores.put(code, score * (1 - weight)));
        counts.forEach((code, count) -> scores.merge(code, weight * count / offers, Double::sum));
        scores.values().removeIf(score -> score < MIN_RETAINED_SCORE);
        // 只在比较时折算本轮确认的正负分歧。Redis 保存原始支持率，避免逐日重复打折或丢失旧证据。
        ToDoubleFunction<String> comparisonScore =
            code -> scores.getOrDefault(code, 0.0) * factors.getOrDefault(code, 1.0);
        List<String> challengers =
            eligible.stream().sorted(Comparator.comparingDouble(comparisonScore).reversed()).toList();
        for (int index = 0; index < Math.min(DISPLAY_LIMIT, published.size() + 1); index++) {
            String incumbent = index < published.size() ? published.get(index) : null;
            int dailyPosition = incumbent == null ? -1 : eligible.indexOf(incumbent);
            // 跨日证据只确认当天算法支持的相对胜负，不能让榜尾候选跳过当天仍排在它前面的词条。
            List<String> dailyLeaders = dailyPosition < 0 ? eligible : eligible.subList(0, dailyPosition);
            List<String> protectedPrefix = published.subList(0, Math.min(index + 1, published.size()));
            String challenger = null;
            for (String candidate : challengers) {
                if (dailyLeaders.contains(candidate) && !protectedPrefix.contains(candidate)) {
                    challenger = candidate;
                    break;
                }
            }
            if (challenger == null)
                continue;
            double incumbentScore = incumbent == null ? 0 : comparisonScore.applyAsDouble(incumbent);
            if (comparisonScore.applyAsDouble(challenger) - incumbentScore < SCORE_LEAD_REQUIRED)
                continue;
            ChallengeDTO old = prior.challenge();
            int confirmations = old != null && old.position() == index && old.candidate().equals(challenger)
                ? old.confirmations() + 1 : 1;
            if (confirmations < REQUIRED_CONFIRMATIONS)
                return new RankedSide(published,
                    new SideDTO(scores, new ChallengeDTO(index, challenger, confirmations)));
            List<String> revised = new ArrayList<>(published);
            int previousPosition = revised.indexOf(challenger);
            if (previousPosition >= 0)
                Collections.swap(revised, index, previousPosition);
            else if (incumbent == null)
                revised.add(challenger);
            else
                revised.set(index, challenger);
            return new RankedSide(List.copyOf(revised), new SideDTO(scores, null));
        }
        return new RankedSide(published, new SideDTO(scores, null));
    }

    /** 单次采样的紧凑水位及仍在本轮内存中的新增挂牌。 */
    private record Observation(Instant latestCreatedAt, Map<Long, Integer> quoteBands,
        List<WarframeRivenMarketListingDTO> novel) {
    }

    /** 最终展示的词条顺序和供下一轮使用的得分。 */
    private record RankedSide(List<String> order, SideDTO state) {
    }
}
