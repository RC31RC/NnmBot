package com.nnm.bot.warframe.runtime.client.worldstate.exchange;

import org.springframework.http.ResponseEntity;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

/** 英文 Wiki 的四份公开页面。只接受含轮次的固定列数据表。 */
@HttpExchange(accept = "text/html", headers = "User-Agent=NnmBot/1.0 (Warframe weekly reward lookup)")
public interface WarframeEnglishWikiHttpExchange {
    /** 言录使每周商品。 */
    @GetExchange("/w/Acrithis/Current_Offerings")
    ResponseEntity<String> acrithis();

    /** 沉沦之地的普通与钢铁奖励列。 */
    @GetExchange("/w/Descendia")
    ResponseEntity<String> descendia();

    /** 信条武器的玩家上报元素和百分比。 */
    @GetExchange("/w/Ergo_Glast")
    ResponseEntity<String> tenet();

    /** 终幕武器的玩家上报批次、元素和百分比。 */
    @GetExchange("/w/Eleanor_Nightingale")
    ResponseEntity<String> coda();
}
