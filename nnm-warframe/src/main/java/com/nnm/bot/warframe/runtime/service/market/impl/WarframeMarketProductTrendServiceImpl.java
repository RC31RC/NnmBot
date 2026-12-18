package com.nnm.bot.warframe.runtime.service.market.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.TrendWindow;
import com.nnm.bot.warframe.runtime.mapper.market.WarframeMarketItemMapper;
import com.nnm.bot.warframe.runtime.pojo.dto.market.MarketStatisticDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemSummaryDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketStatisticsDTO;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketProductTrendQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeMarketProductTrendVO;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeMarketProductTrendVO.SummaryVO;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframePricePointVO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketProductTrendService;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketService;
import jakarta.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** 用市场官方成交桶计算同等级商品的成交量和走势。 */
@Service
public class WarframeMarketProductTrendServiceImpl implements WarframeMarketProductTrendService {
    /** 复用市场元数据及成交统计缓存。 */
    @Resource
    private WarframeMarketService warframeMarketService;

    /**
     * 查找Warframe Market商品趋势。
     *
     * @param warframeMarketProductTrendQuery 查询
     * @return 匹配到的结果，找不到时为空
     */
    @Override
    public Optional<WarframeMarketProductTrendVO>
        find(WarframeMarketProductTrendQuery warframeMarketProductTrendQuery) {
        Optional<WarframeMarketStatisticsDTO> snapshot =
            warframeMarketService.fetchStatistics(warframeMarketProductTrendQuery.slug());
        if (snapshot.isEmpty())
            return Optional.empty();
        WarframeMarketStatisticsDTO warframeMarketStatistics = snapshot.get();
        WarframeMarketItemDTO warframeMarketItem =
            warframeMarketService.itemDetails(warframeMarketProductTrendQuery.slug()).orElse(null);
        Integer maxRank = warframeMarketItem == null ? null : warframeMarketItem.maxRank();
        boolean ranked = (maxRank != null && maxRank > 0)
            || warframeMarketStatistics.days90().stream().anyMatch(row -> row.modRank() != null)
            || warframeMarketStatistics.hours48().stream().anyMatch(row -> row.modRank() != null);
        Integer rank = ranked ? 0 : null;
        if (ranked && warframeMarketProductTrendQuery.maxRank()) {
            if (maxRank == null)
                return Optional.empty();
            rank = maxRank;
        }
        List<MarketStatisticDTO> hours = eligible(warframeMarketStatistics.hours48(), rank);
        List<MarketStatisticDTO> days = eligible(warframeMarketStatistics.days90(), rank);
        List<WarframePricePointVO> points =
            (warframeMarketProductTrendQuery.window() == TrendWindow.HOURS_48 ? hours : days).stream()
                .map(WarframeMarketProductTrendServiceImpl::point).filter(Objects::nonNull)
                .sorted(Comparator.comparing(WarframePricePointVO::time)).distinct().toList();
        WarframeMarketItemSummaryDTO item = warframeMarketItem == null ? null : WarframeMarketItemSummaryDTO
            .from(warframeMarketItem, WarframeMarketItemMapper.localizedDescription(warframeMarketItem));
        String name = item == null ? warframeMarketProductTrendQuery.slug()
            : CharSequenceUtil.blankToDefault(item.name(), warframeMarketProductTrendQuery.slug());
        String description = item == null ? null : item.description();
        String icon = item == null ? null : item.icon();
        return Optional
            .of(new WarframeMarketProductTrendVO(name, description, icon, warframeMarketStatistics.platform(), rank,
                warframeMarketProductTrendQuery.window(), summary(hours), summary(days), points));
    }

    /**
     * 返回符合当前条件的符合条件集合。
     *
     * @param data 数据
     * @param rank 排名
     * @return 匹配到的市场{@code Statistic}DTO列表
     */
    private static List<MarketStatisticDTO> eligible(List<MarketStatisticDTO> data, Integer rank) {
        return data.stream()
            .filter(row -> Objects.equals(row.modRank(), rank) && row.volume() != null && row.volume() > 0
                && row.average() != null && row.average().signum() > 0 && row.median() != null
                && row.median().signum() > 0 && point(row) != null)
            .toList();
    }

    /**
     * 返回积分。
     *
     * @param marketStatistic 市场{@code Statistic}
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    private static WarframePricePointVO point(MarketStatisticDTO marketStatistic) {
        if (CharSequenceUtil.isBlank(marketStatistic.datetime()))
            return null;
        try {
            return new WarframePricePointVO(Instant.parse(marketStatistic.datetime()), marketStatistic.average(),
                marketStatistic.median());
        } catch (DateTimeParseException invalidTimestamp) {
            return null;
        }
    }

    /**
     * 返回摘要。
     *
     * @param rows 数据行集合
     * @return 摘要
     */
    private static SummaryVO summary(List<MarketStatisticDTO> rows) {
        long count = rows.stream().mapToLong(MarketStatisticDTO::volume).sum();
        if (count == 0)
            return new SummaryVO(0, null, null, null);
        BigDecimal turnover = rows.stream().map(row -> row.average().multiply(BigDecimal.valueOf(row.volume())))
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new SummaryVO(count, turnover.setScale(0, RoundingMode.HALF_UP),
            turnover.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP),
            MarketPriceStatistics.weightedMedian(rows, count));
    }
}
