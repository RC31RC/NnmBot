package com.nnm.bot.warframe.runtime.pojo.vo.vendor;

import com.nnm.bot.core.plugin.annotation.CommandTextHidden;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldPriceVO;
import java.time.Instant;
import java.util.List;

/** 本周言录使商品与可选的官方目录。 */
public record AcrithisVO(Instant expiry, boolean manual, int limit, List<OfferVO> options, List<OfferVO> selected) {
    /** 数量及名称由已采纳的商品记录提供。 */
    public record OfferVO(@CommandTextHidden String key, String name, @CommandTextHidden String imageUrl, int count,
        List<WarframeWorldPriceVO> prices) {
    }
}
