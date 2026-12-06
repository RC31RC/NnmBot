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
    /** 此类型通过静态成员使用，无需创建实例。 */
    private JmComicHttp() {}

    /**
     * 创建漫画下载所用的 HTTP 客户端。
     *
     * @param jmComicProperties JM配置项
     * @param timeout 允许等待的最长时间
     * @return 构建器
     */
    static OkHttpClient.Builder client(JmComicProperties jmComicProperties, Duration timeout) {
        OkHttpClient.Builder builder = new OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
            .connectTimeout(timeout).callTimeout(timeout).readTimeout(timeout);
        if (StrUtil.isNotBlank(jmComicProperties.getProxyHost())) {
            builder.proxy(new Proxy(Proxy.Type.HTTP,
                new InetSocketAddress(jmComicProperties.getProxyHost(), jmComicProperties.getProxyPort())));
        }
        return builder;
    }

    /**
     * 返回源站。
     *
     * @param configured {@code configured}
     * @return HTTP URL
     */
    static HttpUrl origin(String configured) {
        HttpUrl url = HttpUrl.parse(configured.contains("://") ? configured : "https://" + configured);
        if (url == null || !isSecureTransport(url) || !url.encodedPath().equals("/") || url.query() != null
            || url.fragment() != null || hasCredentials(url)) {
            throw new IllegalArgumentException("Invalid JM origin");
        }
        return url;
    }

    /**
     * 判断{@code Secure}传输是否成立。
     *
     * @param url URL
     * @return {@code Secure}传输是否成立
     */
    static boolean isSecureTransport(HttpUrl url) {
        return url.isHttps() || switch (url.host()) {
            case "localhost", "127.0.0.1", "::1" -> true;
            default -> false;
        };
    }

    /**
     * 检查{@code same}源站是否满足条件。
     *
     * @param left 左侧参与运算的值
     * @param right 右侧参与运算的值
     * @return 检查通过时返回 true
     */
    static boolean sameOrigin(HttpUrl left, HttpUrl right) {
        return left.scheme().equals(right.scheme()) && left.host().equals(right.host()) && left.port() == right.port();
    }

    /**
     * 判断是否存在凭据。
     *
     * @param url URL
     * @return 是否存在凭据
     */
    static boolean hasCredentials(HttpUrl url) {
        return !url.username().isEmpty() || !url.password().isEmpty();
    }

    /**
     * 返回URL。
     *
     * @param configured {@code configured}
     * @return HTTP URL
     */
    static HttpUrl url(String configured) {
        HttpUrl value = HttpUrl.parse(configured);
        if (value == null || !isSecureTransport(value) || hasCredentials(value) || value.fragment() != null) {
            throw new IllegalArgumentException("Invalid JM URL");
        }
        return value;
    }

    /**
     * 读取字节。
     *
     * @param responseBody 响应体
     * @param limit 最多处理的条目数
     * @return 读取字节
     * @throws IOException 发生读取、写入或传输错误
     */
    static byte[] readBytes(ResponseBody responseBody, int limit) throws IOException {
        if (responseBody == null) {
            throw new IOException("JM response body missing");
        }
        byte[] bytes = responseBody.byteStream().readNBytes(limit + 1);
        if (bytes.length > limit) {
            throw new IOException("JM response exceeded byte limit");
        }
        return bytes;
    }
}
