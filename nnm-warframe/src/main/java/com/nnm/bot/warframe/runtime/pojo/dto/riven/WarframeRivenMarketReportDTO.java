package com.nnm.bot.warframe.runtime.pojo.dto.riven;

import java.util.List;
import java.util.Map;

/** 单个市场族同轮发布的榜单、续算状态与核验统计，只有授权核验读取统计。 */
public record WarframeRivenMarketReportDTO(WarframeRivenMarketGuidancePublicationDTO publication,
    StatisticsDTO statistics) {
    /** 两个直售窗口去重后的样本。core 是当轮发布榜单的前三正面，价格单位为白金。 */
    public record StatisticsDTO(int listings, int sellers, int missingSellers, int priceFloor, int highListings,
        List<String> core, Map<String, AttributeDTO> positive, Map<String, AttributeDTO> negative,
        List<CombinationDTO> combinations) {
    }

    /** 非核心正面的特殊搭配。第二条可为负向核心属性，数量按去重后的整张卡计算。 */
    public record CombinationDTO(String first, String second, boolean secondNegative, int listings, int sellers,
        int highListings) {
    }

    /**
     * 按词条方向独立统计。sellers 只计有标识的独立卖家，missingSellers 为缺标识的挂牌数。 medianPrice 是全部匹配挂牌的要价中位数，withCorePair 要求另有至少两条核心正面。
     */
    public record AttributeDTO(int listings, int sellers, int missingSellers, double medianPrice, int highListings,
        int withCorePair) {
    }
}
