package com.nnm.bot.core.http;

import com.nnm.bot.common.config.http.HttpClientProperties;
import com.nnm.bot.common.http.NnmRestClientFactory;
import io.github.rdt.exception.RdtException;
import io.github.rdt.ratelimit.RateLimiterTemplate;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.time.Duration;
import java.util.Locale;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

/** 使用 Redis 为各实例向同一主机发出的声明式 HTTP 请求分配共享许可。 */
@Component(NnmRestClientFactory.EXCHANGE_RATE_LIMIT_INTERCEPTOR)
public class HttpExchangeRateLimitInterceptor implements ClientHttpRequestInterceptor {
    private static final String KEY_PREFIX = "http-exchange-host:";

    /** 提供主机级请求间隔和单次许可等待预算。 */
    @Resource
    private HttpClientProperties httpClientProperties;
    /** 请求开始时获取 RDT 限流器，避免 HTTP 代理初始化时访问 Redis。 */
    @Resource
    private ObjectProvider<RateLimiterTemplate> rateLimiterTemplateProvider;

    /** 每次实际发送（含重试）都消耗许可；满载沿用 HTTP 429 的业务处理。 */
    @Override
    public ClientHttpResponse intercept(HttpRequest httpRequest, byte[] body, ClientHttpRequestExecution execution)
        throws IOException {
        String host = httpRequest.getURI().getHost();
        if (host != null) {
            String normalizedHost = host.toLowerCase(Locale.ROOT);
            Duration interval = httpClientProperties.getExchangeRateLimits().get(normalizedHost);
            if (interval != null) {
                acquire(normalizedHost, interval);
            }
        }
        return execution.execute(httpRequest, body);
    }

    /** 许可服务不可用时保留失败原因，并在调用方收到响应前停止发送。 */
    private void acquire(String host, Duration interval) {
        RateLimiterTemplate rateLimiter = rateLimiterTemplateProvider.getIfAvailable();
        if (rateLimiter == null) {
            throw new RestClientException("HTTP exchange rate limiter is unavailable for " + host);
        }
        // 配额是 RDT 限流键的配置。应用统一调整间隔后使用新键，旧配额由 Redis 按闲置期限清理。
        String key = KEY_PREFIX + host + ":" + interval.toMillis();
        Duration waitLimit = httpClientProperties.getExchangeRateLimitWait();
        try {
            if (rateLimiter.tryAcquire(key, 1, interval, waitLimit)) {
                return;
            }
        } catch (RdtException failure) {
            throw new RestClientException("HTTP exchange rate limiter failed for " + host, failure);
        }
        HttpHeaders responseHeaders = new HttpHeaders();
        responseHeaders.set(HttpHeaders.RETRY_AFTER, Long.toString(Math.ceilDiv(interval.toMillis(), 1000)));
        String reason = "Local HTTP exchange rate limit reached for " + host + " (request not sent, intervalMs="
            + interval.toMillis() + ", waitLimitMs=" + waitLimit.toMillis() + ")";
        throw HttpClientErrorException.create(reason, HttpStatus.TOO_MANY_REQUESTS,
            HttpStatus.TOO_MANY_REQUESTS.getReasonPhrase(), responseHeaders, null, null);
    }
}
