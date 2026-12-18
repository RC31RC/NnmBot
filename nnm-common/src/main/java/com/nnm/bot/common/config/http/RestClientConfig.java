package com.nnm.bot.common.config.http;

import java.net.http.HttpClient.Builder;
import com.nnm.bot.common.http.ResponseSizeLimitInterceptor;
import lombok.extern.slf4j.Slf4j;
import jakarta.annotation.Resource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.net.http.HttpClient;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;

/**
 * 全局 {@link RestClient} 配置。
 * <p>
 * 底层基于 Java 21 {@link HttpClient} + {@link JdkClientHttpRequestFactory}，连接/读取超时可配。 默认执行标准 SSL 证书校验。确需排查本地代理证书问题时，可临时启用
 * {@code nnm.system.http.trust-all-certs}。
 * </p>
 */
@Slf4j
@Configuration
@EnableConfigurationProperties(HttpClientProperties.class)
public class RestClientConfig {

    /** 提供连接超时、读取超时与 TLS 策略。 */
    @Resource
    private HttpClientProperties httpClientProperties;

    /** 提供直读 HTTP 原始响应的共享客户端；其他接口仍使用现有 RestClient 链路。 */
    @Bean("nnmRawHttpClient")
    public HttpClient nnmRawHttpClient() {
        httpClientProperties.validate();
        Builder builder = HttpClient.newBuilder().version(HttpClient.Version.HTTP_2)
            .connectTimeout(httpClientProperties.getConnectTimeout()).followRedirects(HttpClient.Redirect.NORMAL);
        if (httpClientProperties.isTrustAllCerts())
            builder.sslContext(createTrustAllSslContext());
        return builder.build();
    }

    /**
     * 为同步 HTTP 客户端创建包含连接和读取超时的传输工厂。
     *
     * @return 客户端HTTP请求工厂
     */
    @Bean
    @ConditionalOnMissingBean(ClientHttpRequestFactory.class)
    public ClientHttpRequestFactory nnmClientHttpRequestFactory() {
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(nnmRawHttpClient());
        requestFactory.setReadTimeout(httpClientProperties.getReadTimeout());
        return requestFactory;
    }

    /**
     * 组装使用应用请求工厂和响应处理规则的 REST 客户端。
     *
     * @param clientHttpRequestFactory 请求工厂
     * @return REST客户端
     */
    @Bean
    @ConditionalOnMissingBean(RestClient.class)
    public RestClient restClient(ClientHttpRequestFactory clientHttpRequestFactory) {
        httpClientProperties.validate();

        return RestClient.builder().requestFactory(clientHttpRequestFactory)
            .requestInterceptor(new ResponseSizeLimitInterceptor(httpClientProperties)).build();
    }

    /**
     * 创建仅供临时诊断使用的信任所有证书 SSLContext。
     */
    private SSLContext createTrustAllSslContext() {
        try {
            TrustManager[] trustAll = new TrustManager[] {new X509TrustManager() {
                /**
                 * REST客户端在此实现中无需执行额外操作。
                 *
                 * @param chain {@code chain}
                 * @param authType 认证类型
                 */
                public void checkClientTrusted(X509Certificate[] chain, String authType) {}

                /**
                 * REST客户端在此实现中无需执行额外操作。
                 *
                 * @param chain {@code chain}
                 * @param authType 认证类型
                 */
                public void checkServerTrusted(X509Certificate[] chain, String authType) {}

                /**
                 * 获取已接受{@code Issuers}。
                 *
                 * @return {@code X}509{@code Certificate}
                 */
                public X509Certificate[] getAcceptedIssuers() {
                    return new X509Certificate[0];
                }
            }};
            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(null, trustAll, new SecureRandom());
            return sslContext;
        } catch (Exception exception) {
            log.error("创建信任所有证书的 SSLContext 失败，将使用默认 SSL 校验", exception);
            throw new IllegalStateException("Failed to create trust-all SSL context", exception);
        }
    }
}
