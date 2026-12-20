package com.nnm.bot.warframe.runtime.pojo.vo.vendor;

import com.nnm.bot.warframe.runtime.pojo.vo.vendor.AcrithisVO.OfferVO;
import java.util.List;

/** 仅携带本期已核实的言录使商品，未上报的候选目录留在管理端。 */
public record AcrithisCardVO(String expiry, String source, int limit, List<OfferVO> offers) {
}
