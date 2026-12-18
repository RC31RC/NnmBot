package com.nnm.bot.warframe.runtime.service.riven.impl;

import com.nnm.bot.warframe.runtime.cache.WarframeRivenSharedCache;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenPriceDayDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenPriceHistoryDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenPriceSampleDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframePricePointVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenPriceTrendVO.HistoryVO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketService;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenPriceHistoryService;
import jakarta.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;

import static com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.MARKET_HISTORY_ZONE;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.PRICE_HISTORY_DAYS;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.priceKey;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.refreshDate;

/** 从 Redis 读取最近七个日历日的采样点，后台独立发布每日低价中位数。 */
@Service
public class WarframeRivenPriceHistoryServiceImpl implements WarframeRivenPriceHistoryService {
    private static final int SAMPLE_LIMIT = 20;
    private static final int MIN_SAMPLE = 3;

    /** 仅在后台读取公开一口价挂牌。 */
    @Resource
    private WarframeMarketService warframeMarketService;
    /** 多实例共享的每日价格样本。 */
    @Resource
    private WarframeRivenSharedCache warframeRivenSharedCache;

    /**
     * 查找Warframe紫卡价格历史记录。
     *
     * @param slug 路由短名
     * @return 历史记录
     */
    @Override
    public HistoryVO find(String slug) {
        LocalDate today = warframeRivenSharedCache.refreshDate();
        String platform = warframeMarketService.platform();
        WarframeRivenPriceHistoryDTO published = warframeRivenSharedCache.priceHistory(priceKey(platform, slug));
        Map<LocalDate, WarframeRivenPriceDayDTO> history = published.samples();
        LocalDate lastSample = history.keySet().stream().max(LocalDate::compareTo).orElse(today);
        List<LocalDate> days = IntStream.range(0, PRICE_HISTORY_DAYS)
            .mapToObj(lastSample.minusDays(PRICE_HISTORY_DAYS - 1)::plusDays).toList();
        List<WarframePricePointVO> points = days.stream().map(day -> {
            WarframeRivenPriceDayDTO sample = history.get(day);
            return new WarframePricePointVO(day.atStartOfDay(MARKET_HISTORY_ZONE).toInstant(),
                sample == null ? null : sample.price(), null);
        }).toList();
        List<BigDecimal> values =
            points.stream().map(WarframePricePointVO::average).filter(Objects::nonNull).sorted().toList();
        BigDecimal average = published.summary() == null ? null : published.summary().sevenDayAverage();
        WarframeRivenPriceDayDTO latest = history.get(today);
        return new HistoryVO(platform, values.size(), latest == null ? 0 : latest.sampleCount(),
            latest == null ? null : latest.price(), average, values.isEmpty() ? null : values.getLast(),
            values.isEmpty() ? null : values.getFirst(), points, latest == null);
    }

    /**
     * 采集武器在指定轮次的低价挂牌参考样本。
     *
     * @param slug 路由短名
     * @param day 统计、缓存或查询使用的业务日期
     * @return 匹配到的结果，找不到时为空
     */
    @Override
    public Optional<WarframeRivenPriceDayDTO> capture(String slug, LocalDate day) {
        return warframeMarketService.rivenPriceSample(slug)
            .filter(sample -> day.equals(refreshDate(sample.observedAt())))
            .map(WarframeRivenPriceHistoryServiceImpl::median);
    }

    /**
     * 取最低一口价样本的中位数。
     *
     * @param sample 样本
     * @return Warframe紫卡价格日期
     */
    private static WarframeRivenPriceDayDTO median(WarframeRivenPriceSampleDTO sample) {
        List<Integer> prices = sample.prices().stream().sorted().limit(SAMPLE_LIMIT).toList();
        if (prices.size() < MIN_SAMPLE)
            return new WarframeRivenPriceDayDTO(null, prices.size());
        int middle = prices.size() / 2;
        BigDecimal price = BigDecimal.valueOf(prices.get(middle));
        if (prices.size() % 2 == 0)
            price = price.add(BigDecimal.valueOf(prices.get(middle - 1))).divide(BigDecimal.TWO);
        return new WarframeRivenPriceDayDTO(price, prices.size());
    }
}
