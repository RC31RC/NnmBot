package com.nnm.bot.warframe.runtime.pojo.vo.vendor;

import com.nnm.bot.core.plugin.annotation.CommandTextHidden;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldPriceVO;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/** 本周言录使商品与可选的官方目录。 */
public record AcrithisVO(Instant expiry, String source, @CommandTextHidden List<String> manualKeys, int limit,
    List<OfferVO> options, List<OfferVO> selected) {
    /** 人工选择与 Wiki 条目分开，后台编辑不把采集商品误存为手工确认。 */
    public AcrithisVO {
        manualKeys = List.copyOf(manualKeys);
    }

    /** 数量及名称由已采纳的商品记录提供。 */
    public record OfferVO(@CommandTextHidden String key, String name, @CommandTextHidden String imageUrl, int count,
        List<WarframeWorldPriceVO> prices, @CommandTextHidden boolean editablePrice,
        @CommandTextHidden Set<String> manualPriceKeys) {
    }
}
