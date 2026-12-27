package com.nnm.bot.warframe.runtime.pojo.vo.vendor;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.nnm.bot.core.plugin.annotation.CommandTextHidden;
import java.util.List;

/** 娜塔喀萨本周实报的商品及每份兑换所需的全部材料。 */
public record NatahgasaCardVO(@JsonPropertyDescription("截止") String expiry,
    @JsonPropertyDescription("状态") String status, @JsonPropertyDescription("商品") List<OfferVO> offers) {

    /** 份数与每份物品数量分开保留，不能把总量当成一次兑换所得。 */
    public record OfferVO(@JsonPropertyDescription("物品") String name, @CommandTextHidden String imageUrl,
        @JsonPropertyDescription("每份数量") int count, @JsonPropertyDescription("份数") int multiplier,
        @JsonPropertyDescription("所需材料") List<CostVO> costs) {
    }

    /** 不将材料名称拼进报价说明，模板能按列对齐数量。 */
    public record CostVO(@JsonPropertyDescription("材料") String name, @CommandTextHidden String imageUrl,
        @JsonPropertyDescription("数量") int count) {
    }
}
