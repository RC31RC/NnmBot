package com.nnm.bot.warframe.runtime.pojo.vo.market;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

/** 仅渲染时补充货币、信誉和标题图标。展开订单或拍卖字段，保持已有模板的顶层变量名。 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record WarframeMarketTemplateVO<T>(@JsonUnwrapped T data, String platinumIcon, String ducatsIcon,
    String reputationIcon, String headerImageUrl) {
}
