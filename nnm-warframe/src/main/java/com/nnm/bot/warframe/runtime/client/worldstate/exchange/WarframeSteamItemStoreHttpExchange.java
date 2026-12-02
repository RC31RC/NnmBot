package com.nnm.bot.warframe.runtime.client.worldstate.exchange;

import com.nnm.bot.warframe.runtime.rawdata.worldstate.SteamItemStorePageRawData;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

/** Steam 自营 Warframe TennoGen Item Store 的公开国区报价目录。 */
@HttpExchange(accept = MediaType.APPLICATION_JSON_VALUE)
public interface WarframeSteamItemStoreHttpExchange {
    String BASE_URL = "https://store.steampowered.com";
    String ITEM_STORE_PATH = "/itemstore/230410";

    /**
     * 读取 Steam 国区商店目录页。英文用于匹配已采纳的官方商品名。
     *
     * @param start 目录中的零起始偏移量
     * @param count 本次请求的最大商品数
     * @return 带商品卡片与总数的 HTTP 响应
     */
    @GetExchange(ITEM_STORE_PATH + "/ajaxgetitemdefs/?cc=cn&l=english")
    ResponseEntity<SteamItemStorePageRawData> fetch(@RequestParam("start") int start, @RequestParam("count") int count);
}
