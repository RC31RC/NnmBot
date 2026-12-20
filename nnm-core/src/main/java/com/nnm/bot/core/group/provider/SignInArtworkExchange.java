package com.nnm.bot.core.group.provider;

import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.service.annotation.GetExchange;

/** 仅请求已校验的签到插画目录和图片，使用独立响应上限和单次读取时限。 */
interface SignInArtworkExchange {
    /** 由调用方按目录 JSON 或 JPEG 校验响应内容。 */
    @GetExchange
    ResponseEntity<byte[]> fetch(URI source);
}
