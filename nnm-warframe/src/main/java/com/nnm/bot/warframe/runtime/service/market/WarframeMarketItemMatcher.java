package com.nnm.bot.warframe.runtime.service.market;

import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemMatchDTO;
import java.util.List;

/** 在已采纳的交易目录中确认商品身份。 */
public interface WarframeMarketItemMatcher {
    /** 合并交易商品或拍卖武器的完整名称词段，避免型号和平台同名词被当作选项。 */
    List<String> groupMarketName(List<String> words, WarframeOfficialDataDomain domain);

    /**
     * 按完整名称、展开的别名及错字匹配可交易商品。
     *
     * @param input 已分离出命令选项的商品名称
     * @return 命中的商品及其匹配依据，无法唯一确认时保留并列候选
     */
    List<WarframeMarketItemMatchDTO> match(String input);
}
