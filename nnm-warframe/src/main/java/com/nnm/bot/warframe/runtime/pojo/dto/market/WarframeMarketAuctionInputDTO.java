package com.nnm.bot.warframe.runtime.pojo.dto.market;

import java.util.List;

/** 拍卖命令的武器、筛选词段及页码。 */
public record WarframeMarketAuctionInputDTO(List<String> tokens, int page, String error) {
    /** 固定参数快照，避免命令执行期间被调用方修改。 */
    public WarframeMarketAuctionInputDTO {
        tokens = tokens == null ? List.of() : List.copyOf(tokens);
    }
}
