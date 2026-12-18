package com.nnm.bot.warframe.runtime.client.worldstate;

import com.nnm.bot.common.http.HttpClient.HttpResult;
import com.nnm.bot.common.http.HttpClient;
import com.nnm.bot.warframe.runtime.client.worldstate.exchange.WarframeWorldStateHttpExchange;
import com.nnm.bot.warframe.runtime.config.worldstate.WarframeOfficialApiProperties;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** 官方动态 PHP 客户端；不再拉取 PublicExport 原始索引和文件。 */
@Slf4j
@Component
public class WarframeWorldStateApiClient {
    @Resource
    private HttpClient httpClient;
    @Resource
    private WarframeWorldStateHttpExchange warframeWorldStateHttpExchange;
    @Resource
    private WarframeOfficialApiProperties warframeOfficialApiProperties;

    /**
     * 获取世界状态结果。
     *
     * @return HTTP结果对象。
     */
    public HttpClient.HttpResult fetchWorldStateResult() {
        HttpResult httpResult = httpClient.executeGet(warframeOfficialApiProperties.getWorldStateUrl().toString(),
            () -> warframeWorldStateHttpExchange.fetch(warframeOfficialApiProperties.getLanguage()));
        if (!httpResult.isSuccess())
            log.warn("Failed to fetch Warframe world state: {}", httpResult.statusCode());
        return httpResult;
    }
}
