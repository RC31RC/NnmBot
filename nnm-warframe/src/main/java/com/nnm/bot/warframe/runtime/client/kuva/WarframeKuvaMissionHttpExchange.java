package com.nnm.bot.warframe.runtime.client.kuva;

import java.net.URI;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

/** WFCD 赤毒任务流的 HTTP 协议定义。 */
@HttpExchange(accept = MediaType.APPLICATION_JSON_VALUE)
public interface WarframeKuvaMissionHttpExchange {

    /** 本接口的默认排期文件地址。 */
    String DEFAULT_URL = "https://10o.io/kuvalog.json";

    /**
     * 获取当前赤毒任务流文本。
     *
     * @param overrideUrl 可选的完整来源地址，未配置时使用注解的 URL。
     * @return 上游 HTTP 响应。
     */
    @GetExchange(DEFAULT_URL)
    ResponseEntity<String> fetch(@Nullable URI overrideUrl);
}
