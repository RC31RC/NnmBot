package com.nnm.bot.warframe.runtime.client.arbitration;

import java.net.URI;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

/** browse.wf 仲裁排期文本的 HTTP 协议定义。 */
@HttpExchange(accept = MediaType.TEXT_PLAIN_VALUE)
public interface WarframeArbitrationHttpExchange {

    /** 本接口的默认排期文件地址。 */
    String DEFAULT_URL = "https://browse.wf/arbys.txt";

    /**
     * 获取仲裁排期文本。
     *
     * @param acceptEncoding 上游内容编码协商值。
     * @param overrideUrl 可选的完整来源地址，未配置时使用注解的 URL。
     * @return 上游 HTTP 响应。
     */
    @GetExchange(DEFAULT_URL)
    ResponseEntity<String> fetch(@RequestHeader("Accept-Encoding") String acceptEncoding, @Nullable URI overrideUrl);
}
