package com.nnm.bot.qqsdk.api;

import java.net.URI;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.service.annotation.DeleteExchange;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PatchExchange;
import org.springframework.web.service.annotation.PostExchange;
import org.springframework.web.service.annotation.PutExchange;

/** QQ 官方 JSON 请求的 Spring 声明式传输边界。URI 参数允许复用官方动态路径和 Token 地址。 */
@HttpExchange(accept = MediaType.APPLICATION_JSON_VALUE)
public interface QqOfficialHttpExchange {

    /**
     * 返回读取。
     *
     * @param uri URI
     * @param headers 标头
     * @return 包含字符串的响应
     */
    @GetExchange
    ResponseEntity<String> get(URI uri, @RequestHeader Map<String, String> headers);

    /**
     * 返回{@code post}。
     *
     * @param uri URI
     * @param headers 标头
     * @param body 正文
     * @return 包含字符串的响应
     */
    @PostExchange(contentType = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<String> post(URI uri, @RequestHeader Map<String, String> headers,
        @RequestBody(required = false) Object body);

    /**
     * 返回{@code put}。
     *
     * @param uri URI
     * @param headers 标头
     * @param body 正文
     * @return 包含字符串的响应
     */
    @PutExchange(contentType = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<String> put(URI uri, @RequestHeader Map<String, String> headers,
        @RequestBody(required = false) Object body);

    /**
     * 返回{@code patch}。
     *
     * @param uri URI
     * @param headers 标头
     * @param body 正文
     * @return 包含字符串的响应
     */
    @PatchExchange(contentType = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<String> patch(URI uri, @RequestHeader Map<String, String> headers,
        @RequestBody(required = false) Object body);

    /**
     * 删除QQ 官方HTTP交易。
     *
     * @param uri URI
     * @param headers 标头
     * @return 包含字符串的响应
     */
    @DeleteExchange
    ResponseEntity<String> delete(URI uri, @RequestHeader Map<String, String> headers);
}
