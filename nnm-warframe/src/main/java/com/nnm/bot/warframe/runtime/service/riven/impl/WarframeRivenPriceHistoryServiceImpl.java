package com.nnm.bot.warframe.runtime.service.riven.impl;

import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.warframe.runtime.cache.WarframeRivenMarketCache;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenPriceDayDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenPriceSampleDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframePricePointVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenPriceTrendVO.HistoryVO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketService;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenPriceHistoryService;
import jakarta.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;

/** 按需采样低价区，Redis 批量取得最近七个日历日的可用点。 */
@Service
public class WarframeRivenPriceHistoryServiceImpl implements WarframeRivenPriceHistoryService {
    private static final ZoneId MARKET_DAY_ZONE = ZoneId.of("Asia/Shanghai");
    private static final int DAYS = 7;
    private static final int SAMPLE_LIMIT = 20;
    private static final int MIN_SAMPLE = 3;
    /** 只读取公开低价一口价窗口。 */
    @Resource
    private WarframeMarketService marketService;
    /** 不落库的共享短期价格样本。 */
    @Resource
    private WarframeRivenMarketCache cache;
    /** 用北京时间识别每个日样本。 */
    @Resource
    private Clock clock;

    @Override
    public HistoryVO find(String slug) {
        String platform = marketService.platform();
        LocalDate today = clock.instant().atZone(MARKET_DAY_ZONE).toLocalDate();
        List<LocalDate> dates = IntStream.range(0, DAYS).mapToObj(today.minusDays(DAYS - 1)::plusDays).toList();
        List<String> names = dates.stream().map(day -> "low-price:" + platform + ":" + slug + ":" + day).toList();
        Map<String, WarframeRivenPriceDayDTO> history = cache.history(names, WarframeRivenPriceDayDTO.class);
        String currentKey = names.getLast();
        WarframeRivenPriceDayDTO current = history.get(cache.key(currentKey));
        if (current == null) {
            current = cache.get(currentKey, WarframeRivenPriceDayDTO.class,
                value -> value.price() == null ? Duration.ofMinutes(30) : Duration.ofDays(DAYS + 1),
                () -> capture(slug, today)).orElse(null);
        }
        WarframeRivenPriceDayDTO latest = current;
        List<WarframePricePointVO> points = IntStream.range(0, DAYS).mapToObj(index -> {
            WarframeRivenPriceDayDTO at = index == DAYS - 1 ? latest : history.get(cache.key(names.get(index)));
            return new WarframePricePointVO(dates.get(index).atStartOfDay(MARKET_DAY_ZONE).toInstant(),
                at == null ? null : at.price(), null);
        }).toList();
        List<BigDecimal> values =
            points.stream().map(WarframePricePointVO::average).filter(Objects::nonNull).sorted().toList();
        BigDecimal average = values.isEmpty() ? null : values.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
            .divide(BigDecimal.valueOf(values.size()), 2, RoundingMode.HALF_UP);
        return new HistoryVO(platform, values.size(), latest == null ? 0 : latest.sampleCount(),
            points.getLast().average(), average, values.isEmpty() ? null : values.getLast(),
            values.isEmpty() ? null : values.getFirst(), points);
    }

    private WarframeRivenPriceDayDTO capture(String slug, LocalDate day) {
        Optional<WarframeRivenPriceSampleDTO> sample;
        try {
            sample = marketService.rivenPriceSample(slug);
        } catch (BusinessException | SystemException failure) {
            sample = Optional.empty();
        }
        List<Integer> prices =
            sample.filter(value -> day.equals(value.observedAt().atZone(MARKET_DAY_ZONE).toLocalDate())).stream()
                .flatMap(value -> value.prices().stream()).sorted().limit(SAMPLE_LIMIT).toList();
        if (prices.size() < MIN_SAMPLE)
            return new WarframeRivenPriceDayDTO(null, prices.size());
        int middle = prices.size() / 2;
        BigDecimal price = BigDecimal.valueOf(prices.get(middle));
        if (prices.size() % 2 == 0)
            price = price.add(BigDecimal.valueOf(prices.get(middle - 1))).divide(BigDecimal.TWO);
        return new WarframeRivenPriceDayDTO(price, prices.size());
    }
}
