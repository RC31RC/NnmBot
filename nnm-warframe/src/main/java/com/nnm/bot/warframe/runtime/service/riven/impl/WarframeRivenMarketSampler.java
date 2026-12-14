package com.nnm.bot.warframe.runtime.service.riven.impl;

import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketListingDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketSampleDTO;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 合并两个高价搜索窗口，并为同一武器计算选词与重排的价格下限。 */
final class WarframeRivenMarketSampler {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private WarframeRivenMarketSampler() {}

    static final int MIN_LISTINGS = 8;

    /**
     * 从符合时效条件的挂牌中抽取用于热门词条计算的高价样本。
     *
     * @param lower 下界
     * @param upper 上界
     * @param pricePercentile 价格{@code Percentile}
     * @param reorderPercentile {@code reorderPercentile}
     * @return Warframe紫卡市场样本
     */
    static WarframeRivenMarketSampleDTO highPriceSample(Optional<List<WarframeRivenMarketListingDTO>> lower,
        Optional<List<WarframeRivenMarketListingDTO>> upper, int pricePercentile, int reorderPercentile) {
        Map<String, WarframeRivenMarketListingDTO> unique = new HashMap<>();
        lower.ifPresent(rows -> rows.forEach(row -> unique.putIfAbsent(row.id(), row)));
        upper.ifPresent(rows -> rows.forEach(row -> unique.putIfAbsent(row.id(), row)));
        List<WarframeRivenMarketListingDTO> ordered =
            unique.values().stream().sorted(Comparator.comparingInt(WarframeRivenMarketListingDTO::price)
                .thenComparing(WarframeRivenMarketListingDTO::id)).toList();
        boolean complete = lower.isPresent() && upper.isPresent();
        if (ordered.isEmpty())
            return new WarframeRivenMarketSampleDTO(complete, 0, 0, List.of(), List.of());
        // 两个分位都以合并去重后的原始样本计算，保留临界同价的挂牌。
        int floor = priceFloor(ordered, pricePercentile);
        int reorderFloor = Math.max(floor, priceFloor(ordered, reorderPercentile));
        return new WarframeRivenMarketSampleDTO(complete, floor, reorderFloor, ordered,
            ordered.stream().filter(row -> row.price() >= floor).toList());
    }

    /**
     * 计算或读取价格楼层。
     *
     * @param ordered {@code ordered}
     * @param pricePercentile 价格{@code Percentile}
     * @return 价格楼层
     */
    private static int priceFloor(List<WarframeRivenMarketListingDTO> ordered, int pricePercentile) {
        int percentileIndex = (ordered.size() - 1) * pricePercentile / 100;
        // 价格分位偏高时，放宽到支撑排序所需的最少挂牌。
        int lastCutWithEnoughRows = Math.max(0, ordered.size() - MIN_LISTINGS);
        return ordered.get(Math.min(percentileIndex, lastCutWithEnoughRows)).price();
    }
}
