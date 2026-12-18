package com.nnm.bot.core.jmcomic.model;

import okhttp3.HttpUrl;

/** 阅读接口按页序提供的图片地址和纵向分片数，零表示无需重排。 */
public record JmComicPageDTO(HttpUrl url, int segments) {
}
