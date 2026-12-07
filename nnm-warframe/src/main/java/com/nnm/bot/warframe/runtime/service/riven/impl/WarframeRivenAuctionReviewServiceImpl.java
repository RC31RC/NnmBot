package com.nnm.bot.warframe.runtime.service.riven.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenAttributeDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenFamilyDTO;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenWeaponService;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.ReferenceRangeStatus;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionEntryDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionEntryDTO.AuctionItemDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionPageDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeRivenAuctionParseDTO.ResolvedDTO;
import com.nnm.bot.warframe.runtime.pojo.query.riven.WarframeRivenInsightsQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeMarketAuctionVO.AuctionReviewVO;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeMarketAuctionVO.AuctionStatVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenAnalysisVO.AttributeVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenAnalysisVO.ReferenceRangeVO;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenAuctionReviewService;
import jakarta.annotation.Resource;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;

/** 使用挂牌等级、卡面数值和已选武器的官方系数复核参考评级。 */
@Service
public class WarframeRivenAuctionReviewServiceImpl implements WarframeRivenAuctionReviewService {
    @Resource
    private WarframeRivenWeaponService weaponCatalog;

    /** {@inheritDoc} 武器、等级或词条参数缺失时仍保留数值，不生成推测评级。 */
    @Override
    public Map<String, AuctionReviewVO> review(ResolvedDTO selection, WarframeMarketAuctionPageDTO page) {
        String weaponKey = selection.weapon().gameRef();
        WarframeRivenFamilyDTO family = CharSequenceUtil.isBlank(weaponKey) ? null
            : weaponCatalog.family(weaponKey).orElse(null);
        Map<String, WarframeRivenAttributeDTO> definitions = new LinkedHashMap<>();
        selection.attributeDefinitions().stream().filter(WarframeRivenCardRules::cardAttribute)
            .forEach(definition -> definitions.putIfAbsent(definition.code(), definition));
        Map<String, AuctionReviewVO> reviews = new LinkedHashMap<>();
        for (WarframeMarketAuctionEntryDTO auction : page.auctions().records()) {
            if (auction.item() != null)
                reviews.put(auction.id(), reviewCard(auction.item(), definitions, family));
        }
        return reviews;
    }

    /** 优先按挂牌等级评分。整张卡均不符合时，用多条词条共同确认估算等级。 */
    private static AuctionReviewVO reviewCard(AuctionItemDTO item,
        Map<String, WarframeRivenAttributeDTO> definitions, WarframeRivenFamilyDTO family) {
        List<AttributeVO> attributes = item.attributes().stream().map(attribute -> {
            WarframeRivenAttributeDTO definition = definitions.get(attribute.urlName());
            String name = definition == null ? attribute.urlName()
                : CharSequenceUtil.blankToDefault(definition.effect(), attribute.urlName());
            return new AttributeVO(attribute.urlName(), AuctionStatVO.normalizeName(name), attribute.value(),
                !attribute.positive(), false, "", "", WarframeRivenCardRules.unit(definition));
        }).toList();
        Set<String> positive = attributes.stream().filter(attribute -> !attribute.negative()).map(AttributeVO::code)
            .collect(Collectors.toSet());
        Set<String> negative = attributes.stream().filter(AttributeVO::negative).map(AttributeVO::code)
            .collect(Collectors.toSet());
        Integer rank = item.modRank();
        boolean validLayout = attributes.size() == positive.size() + negative.size()
            && Collections.disjoint(positive, negative);
        boolean validRank = rank != null && rank >= 0 && rank <= WarframeRivenCardRules.MAX_RANK;
        String weaponType = family == null ? null : family.rivenType();
        Double disposition = family == null || family.disposition() == null ? null : family.disposition().doubleValue();
        String weaponKey = family == null ? null : family.selected().uniqueName();
        WarframeRivenInsightsQuery card = new WarframeRivenInsightsQuery(null, weaponType, item.weaponUrlName(), null,
            validLayout ? positive : Set.of(), validLayout ? negative : Set.of(), validRank ? rank : null);
        List<ReferenceRangeVO> ranges = WarframeRivenCardRules.ranges(attributes, definitions, card, weaponType,
            disposition, weaponKey);
        boolean hasMatchingAttribute = ranges.stream().anyMatch(range -> range.status() == ReferenceRangeStatus.IN_RANGE);
        long outsideCount = ranges.stream().filter(range -> range.status() == ReferenceRangeStatus.OUT_OF_RANGE).count();
        Integer inferredRank = null;
        if (!validRank || (!hasMatchingAttribute && outsideCount >= WarframeRivenCardRules.MIN_RANK_EVIDENCE)) {
            List<Integer> candidates = WarframeRivenCardRules.possibleRanks(attributes, definitions, card, weaponType, disposition);
            if (candidates.size() == 1)
                inferredRank = candidates.getFirst();
            // 多条词条与挂牌等级冲突且无唯一估算时，保留原值，避免给出误导性的偏差。
            ranges = WarframeRivenCardRules.ranges(attributes, definitions, card.withRank(inferredRank), weaponType,
                disposition, weaponKey);
        }
        List<ReferenceRangeVO> ratedRanges = ranges;
        List<AuctionStatVO> reviewedAttributes = IntStream.range(0, attributes.size()).mapToObj(index -> {
            AttributeVO attribute = attributes.get(index);
            ReferenceRangeVO range = ratedRanges.get(index);
            return new AuctionStatVO(range.displayName(), attribute.value(), range.units(), attribute.negative(),
                range.deviationPercent(), range.grade(), range.status() == ReferenceRangeStatus.OUT_OF_RANGE);
        }).toList();
        return new AuctionReviewVO(reviewedAttributes, inferredRank);
    }
}
