package com.nnm.bot.warframe.runtime.pojo.dto.market;

import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeMarketBatchPriceVO;
import java.util.List;

/** 一批文字询价先处理首个歧义，全部选定后才查行情。截图无法随按钮重放，保留原逐格提示。 */
public record WarframeMarketBatchResultDTO(WarframeMarketBatchPriceVO prices, String unresolvedName,
    List<WarframeMarketItemMatchDTO> choices) {
    /** 返回报价与等待用户选择互斥。 */
    public WarframeMarketBatchResultDTO {
        choices = List.copyOf(choices);
        if (prices == null ? choices.size() < 2 || unresolvedName == null
            : !choices.isEmpty() || unresolvedName != null)
            throw new IllegalArgumentException("查价需要完整报价或一组待选商品");
    }
}
