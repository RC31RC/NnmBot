package com.nnm.bot.common.http;

import com.nnm.bot.common.config.http.HttpClientProperties;
import java.net.URI;
import java.time.Duration;
import java.util.Objects;

import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

/**
 * 创建基于统一 HTTP 传输配置的声明式 HTTP 客户端。
 *
 * <p>
 * 代理共享请求限流与响应体边界，重试、日志和结果语义仍由调用方的 {@link HttpClient} 统一管理。
 * </p>
 */
@Component
public class NnmRestClientFactory {

    /** 由应用提供的声明式请求共享限流拦截器。 */
    public static final String EXCHANGE_RATE_LIMIT_INTERCEPTOR = "httpExchangeRateLimitInterceptor";

    /** 为声明式接口沿用应用级 TLS、代理与连接策略。 */
    @Resource
    private ClientHttpRequestFactory clientHttpRequestFactory;
    /** 复用连接池，为需要更短读取预算的可选来源配置请求工厂。 */
    @Resource(name = "nnmRawHttpClient")
    private java.net.http.HttpClient rawClient;
    /** 配置未指定来源级限制时的默认 HTTP 响应上限。 */
    @Resource
    private HttpClientProperties httpClientProperties;
    /** 应用可注入共享限流；通用 HTTP 模块自身不依赖集群组件。 */
    @Autowired(required = false)
    @Qualifier(EXCHANGE_RATE_LIMIT_INTERCEPTOR)
    private ClientHttpRequestInterceptor exchangeRateLimitInterceptor;

    /**
     * 创建一个使用指定根地址的 {@code @HttpExchange} 代理。 错误响应被保留为 {@code ResponseEntity}，由上层统一转换为 {@link HttpClient.HttpResult}。
     */
    public <T> T createClient(URI baseUrl, Class<T> serviceType) {
        return createClientWithResponseLimit(baseUrl, serviceType, httpClientProperties.getMaxResponseBodyBytes());
    }

    /** 为特定来源设置读取时限，沿用全局响应大小上限。 */
    public <T> T createClientWithReadTimeout(URI baseUrl, Class<T> serviceType, Duration readTimeout) {
        return createClientWithResponseLimitAndTimeout(baseUrl, serviceType,
            httpClientProperties.getMaxResponseBodyBytes(), readTimeout);
    }

    /**
     * 创建具备来源级响应上限的 {@code @HttpExchange} 代理。
     *
     * @param baseUrl 接口根地址。
     * @param serviceType 声明式接口类型。
     * @param maxResponseBodyBytes 本来源允许读取的最大响应字节数。
     * @return 可调用的声明式接口代理。
     */
    public <T> T createClientWithResponseLimit(URI baseUrl, Class<T> serviceType, long maxResponseBodyBytes) {
        return buildExchangeProxy(baseUrl, serviceType, maxResponseBodyBytes, clientHttpRequestFactory);
    }

    /**
     * 为可选来源使用独立的读取超时，避免按全局预算阻塞业务回复。
     *
     * @param baseUrl 接口根地址
     * @param serviceType 声明式接口类型
     * @param maxResponseBodyBytes 响应读取上限
     * @param readTimeout 单次响应读取预算
     * @return 共享底层 HTTP 连接的代理
     */
    public <T> T createClientWithResponseLimitAndTimeout(URI baseUrl, Class<T> serviceType, long maxResponseBodyBytes,
        Duration readTimeout) {
        JdkClientHttpRequestFactory jdkClientHttpRequestFactory = new JdkClientHttpRequestFactory(rawClient);
        jdkClientHttpRequestFactory.setReadTimeout(readTimeout);
        return buildExchangeProxy(baseUrl, serviceType, maxResponseBodyBytes, jdkClientHttpRequestFactory);
    }

    /**
     * 创建客户端。
     *
     * @param baseUrl 基础 URL
     * @param serviceType 服务类型
     * @param maxResponseBodyBytes 最大响应体字节
     * @param clientHttpRequestFactory 客户端HTTP请求工厂
     * @return T
     */
    private <T> T buildExchangeProxy(URI baseUrl, Class<T> serviceType, long maxResponseBodyBytes,
        ClientHttpRequestFactory clientHttpRequestFactory) {
        Objects.requireNonNull(baseUrl, "baseUrl must not be null");
        Objects.requireNonNull(serviceType, "serviceType must not be null");
        validateBaseUrl(baseUrl);
        if (maxResponseBodyBytes < 1) {
            throw new IllegalArgumentException("maxResponseBodyBytes must be positive");
        }

        RestClient.Builder restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(clientHttpRequestFactory)
            .requestInterceptor(new ResponseSizeLimitInterceptor(httpClientProperties, maxResponseBodyBytes))
            .defaultStatusHandler(HttpStatusCode::isError, (request, response) -> {
                // 声明式结果型客户端必须保留 4xx/5xx 状态，不能提前抛异常。
            });
        if (exchangeRateLimitInterceptor != null) {
            restClient.requestInterceptor(exchangeRateLimitInterceptor);
        }
        return HttpServiceProxyFactory.builderFor(RestClientAdapter.create(restClient.build())).build()
            .createClient(serviceType);
    }

    /**
     * 校验基础 URL。
     *
     * @param baseUrl 基础 URL
     */
    private static void validateBaseUrl(URI baseUrl) {
        if (!baseUrl.isAbsolute() || baseUrl.getHost() == null
            || (!"http".equalsIgnoreCase(baseUrl.getScheme()) && !"https".equalsIgnoreCase(baseUrl.getScheme()))) {
            throw new IllegalArgumentException("baseUrl must be an absolute HTTP URL: " + baseUrl);
        }
    }
}
