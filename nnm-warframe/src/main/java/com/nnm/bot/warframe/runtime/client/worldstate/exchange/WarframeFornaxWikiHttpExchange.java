package com.nnm.bot.warframe.runtime.client.worldstate.exchange;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

/** worldstate.wf.wiki 的结构化首页响应，仅供临时熔城数据适配。 */
@HttpExchange(accept = "text/x-component")
public interface WarframeFornaxWikiHttpExchange {

    /** 以 RSC 请求头读取页面所用的结构化数据帧。 */
    @GetExchange
    ResponseEntity<byte[]> fetch(
        @RequestHeader("RSC")
        String serverComponent);
}
