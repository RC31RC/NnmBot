package com.nnm.bot.warframe.runtime.pojo.dto.market;

import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenAttributeDTO;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.MarketErrorCode;
import java.util.List;

/** 紫卡拍卖条件解析结果，交给调用方查询订单或提示玩家补全条件。 */
public sealed interface WarframeRivenAuctionParseDTO {

    /**
     * 已确认的武器、筛选词条和本次解析使用的定义快照。
     *
     * @param weapon 选中的拍卖武器
     * @param positiveStats 按输入顺序保存的正面词条编码
     * @param negativeStats 按输入顺序保存的负面词条编码
     * @param requireNegative 是否要求存在任意负面词条
     * @param attributeDefinitions 同时供展示阶段使用的词条定义快照
     */
    record ResolvedDTO(WarframeMarketAuctionWeaponDTO weapon, List<String> positiveStats, List<String> negativeStats,
        boolean requireNegative,
        List<WarframeRivenAttributeDTO> attributeDefinitions) implements WarframeRivenAuctionParseDTO {

        /** 固定词条顺序和定义快照，供查询与导航共用。 */
        public ResolvedDTO {
            positiveStats = List.copyOf(positiveStats);
            negativeStats = List.copyOf(negativeStats);
            attributeDefinitions = List.copyOf(attributeDefinitions);
        }
    }

    /**
     * @param candidates 匹配器按原顺序返回的并列武器候选
     * @param filters 剥离武器名后的词条输入，选定挂牌时再按原规则解析
     */
    record AmbiguousWeaponDTO(List<WarframeMarketAuctionWeaponDTO> candidates,
        List<String> filters) implements WarframeRivenAuctionParseDTO {
        /** 固定候选和筛选词段，避免持有原输入的可变子列表。 */
        public AmbiguousWeaponDTO {
            candidates = List.copyOf(candidates);
            filters = List.copyOf(filters);
        }
    }

    /**
     * 无法形成拍卖查询的筛选条件。
     *
     * @param errorCode 阻止查询的条件错误
     * @param attributeToken 待校验后展示的原输入词段，无具体词段时为空
     */
    record InvalidDTO(MarketErrorCode errorCode, String attributeToken) implements WarframeRivenAuctionParseDTO {
    }
}
