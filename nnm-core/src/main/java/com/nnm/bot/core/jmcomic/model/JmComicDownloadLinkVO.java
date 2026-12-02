package com.nnm.bot.core.jmcomic.model;

import java.net.URI;
import java.time.Duration;

/**
 * 整部作品的限时 ZIP 下载地址。
 *
 * @param albumId 作品编号
 * @param pageCount 总页数
 * @param url 可直接下载的对象存储地址
 * @param validity 签发时的有效期
 */
public record JmComicDownloadLinkVO(String albumId, int pageCount, URI url, Duration validity) {
}
