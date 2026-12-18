package com.nnm.bot.warframe.runtime.pojo.query.market;

import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketScreenshotDTO;
import java.util.List;

/** 保留玩家直接填写的名称与 OCR 标签的来源，供选择合适的身份确认规则。 */
public record WarframeMarketBatchPriceQuery(List<String> names, WarframeMarketScreenshotDTO screenshot) {
    /** 固化本次查询的输入。 */
    public WarframeMarketBatchPriceQuery {
        names = List.copyOf(names);
    }
}
