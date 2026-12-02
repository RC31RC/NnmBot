package com.nnm.bot.core.jmcomic.client;

import cn.hutool.core.util.StrUtil;
import com.nnm.bot.core.jmcomic.config.JmComicProperties;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.time.Duration;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.ResponseBody;

/** JM 协议客户端共享的代理、请求时限和可信 origin 校验。 */
final class JmComicHttp {
    private JmComicHttp() {}

    static OkHttpClient.Builder client(JmComicProperties properties, Duration timeout) {
        OkHttpClient.Builder builder = new OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
            .connectTimeout(timeout).callTimeout(timeout).readTimeout(timeout);
        if (StrUtil.isNotBlank(properties.getProxyHost())) {
            builder.proxy(new Proxy(Proxy.Type.HTTP,
                new InetSocketAddress(properties.getProxyHost(), properties.getProxyPort())));
        }
        return builder;
    }

    static HttpUrl origin(String configured) {
        HttpUrl url = HttpUrl.parse(configured.contains("://") ? configured : "https://" + configured);
        if (url == null || !isSecureTransport(url) || !url.encodedPath().equals("/") || url.query() != null
            || url.fragment() != null || hasCredentials(url)) {
            throw new IllegalArgumentException("Invalid JM origin");
        }
        return url;
    }

    static boolean isSecureTransport(HttpUrl url) {
        return url.isHttps() || switch (url.host()) {
            case "localhost", "127.0.0.1", "::1" -> true;
            default -> false;
        };
    }

    static boolean sameOrigin(HttpUrl left, HttpUrl right) {
        return left.scheme().equals(right.scheme()) && left.host().equals(right.host()) && left.port() == right.port();
    }

    static boolean hasCredentials(HttpUrl url) {
        return !url.username().isEmpty() || !url.password().isEmpty();
    }

    static HttpUrl url(String configured) {
        HttpUrl value = HttpUrl.parse(configured);
        if (value == null || !isSecureTransport(value) || hasCredentials(value) || value.fragment() != null) {
            throw new IllegalArgumentException("Invalid JM URL");
        }
        return value;
    }

    static byte[] readBytes(ResponseBody body, int limit) throws IOException {
        if (body == null) {
            throw new IOException("JM response body missing");
        }
        byte[] bytes = body.byteStream().readNBytes(limit + 1);
        if (bytes.length > limit) {
            throw new IOException("JM response exceeded byte limit");
        }
        return bytes;
    }
}
