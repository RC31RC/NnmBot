package com.nnm.bot.warframe.runtime.pojo.dto.riven;

import java.util.List;

/** 同族正面五项，负面零至五项。委托核验绑定原榜轮次、前一次核验和本次操作，手工录入由服务端生成操作编号。 */
public record WarframeRivenReviewDTO(String weapon, List<String> positive, List<String> negative, String reason,
    List<String> sources, String round, String previous, String operation) {
}
