package com.nnm.bot.warframe.runtime.pojo.dto.vendor;

import java.time.Instant;
import java.util.List;

/** 言录使本周人工商品，空列表撤销整组确认。 */
public record AcrithisSelectionDTO(Instant expiry, List<String> keys) {
}
