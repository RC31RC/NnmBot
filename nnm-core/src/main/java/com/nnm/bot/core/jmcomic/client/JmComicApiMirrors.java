package com.nnm.bot.core.jmcomic.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.core.jmcomic.config.JmComicProperties;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.springframework.stereotype.Component;

/** 从上游名单发现移动端镜像，以独立的匿名请求验证可用性后更新地址。 */
@Slf4j
@Component
public class JmComicApiMirrors {
    private static final String DIRECTORY_SALT = "diosfjckwpqpdfjkvnqQjsik";
    private static final int MAX_DIRECTORY_BYTES = 64 * 1024;
    private static final int MAX_CANDIDATES = 8;
    private static final Pattern DNS_NAME =
        Pattern.compile("(?i)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}");

    /** 获取配置镜像、发布源以及探活的时间预算。 */
    @Resource
    private JmComicProperties jmComicProperties;
    /** 解析名单和移动端探活返回。 */
    @Resource
    private ObjectMapper jsonObjectMapper;

    private final ReentrantLock refreshLock = new ReentrantLock();
    private List<HttpUrl> configured;
    private List<HttpUrl> publishers;
    private volatile List<HttpUrl> available;
    private OkHttpClient http;

    /** 初始化JM API镜像集合使用的 HTTP 客户端与请求配置。 */
    @PostConstruct
    void initialize() {
        configured = jmComicProperties.getApiDomains().stream().map(JmComicHttp::origin).distinct().toList();
        publishers =
            jmComicProperties.getApiDiscoveryUrls().stream().map(JmComicHttp::url).distinct().limit(2).toList();
        available = configured;
        http = JmComicHttp.client(jmComicProperties, jmComicProperties.getMirrorProbeTimeout()).build();
    }

    /** 取消JM API镜像集合的在途请求并清空连接池。 */
    @PreDestroy
    void close() {
        http.dispatcher().cancelAll();
        http.connectionPool().evictAll();
    }

    /**
     * 返回符合当前条件的候选项集合。
     *
     * @return 匹配到的HTTP URL列表
     */
    List<HttpUrl> candidates() {
        return available;
    }

    /**
     * 获取新名单并验证移动端响应。轮次全部失败时保留最近的可用快照及配置地址。
     */
    public void refresh() {
        if (!jmComicProperties.isEnabled() || !refreshLock.tryLock()) {
            return;
        }
        try {
            List<HttpUrl> published = discover();
            LinkedHashSet<HttpUrl> candidates = new LinkedHashSet<>(published.isEmpty() ? available : published);
            candidates.addAll(configured);
            List<HttpUrl> healthy = candidates.stream().limit(MAX_CANDIDATES).filter(this::probe).toList();
            if (!healthy.isEmpty()) {
                LinkedHashSet<HttpUrl> next = new LinkedHashSet<>(healthy);
                next.addAll(configured);
                available = List.copyOf(next);
            }
            log.debug("JM 移动端镜像刷新候选数={} 可用数={}", candidates.size(), healthy.size());
        } finally {
            refreshLock.unlock();
        }
    }

    /**
     * 返回符合当前条件的发现集合。
     *
     * @return 匹配到的HTTP URL列表
     */
    private List<HttpUrl> discover() {
        for (HttpUrl publisher : publishers) {
            try (Response response = http.newCall(new Request.Builder().url(publisher).build()).execute()) {
                if (!response.isSuccessful()) {
                    continue;
                }
                byte[] raw = JmComicHttp.readBytes(response.body(), MAX_DIRECTORY_BYTES);
                JsonNode serverList = JmComicMobileProtocol
                    .decode(jsonObjectMapper, new String(raw, StandardCharsets.UTF_8), DIRECTORY_SALT).path("Server");
                List<HttpUrl> next = parseServerList(serverList);
                if (!next.isEmpty()) {
                    return next;
                }
            } catch (IOException failure) {
                log.debug("JM 移动端镜像发布源读取失败，使用其他来源或现有镜像", failure);
            }
        }
        return List.of();
    }

    /**
     * 解析服务端清单。
     *
     * @param nodes {@code nodes}
     * @return 匹配到的HTTP URL列表
     */
    private List<HttpUrl> parseServerList(JsonNode nodes) {
        if (!nodes.isArray()) {
            return List.of();
        }
        LinkedHashSet<HttpUrl> urls = new LinkedHashSet<>();
        for (JsonNode node : nodes) {
            String name = node.asText();
            if (DNS_NAME.matcher(name).matches() && name.length() <= 253) {
                urls.add(new HttpUrl.Builder().scheme("https").host(name).build());
            }
            if (urls.size() == MAX_CANDIDATES) {
                break;
            }
        }
        return new ArrayList<>(urls);
    }

    /**
     * 检查探测是否满足条件。
     *
     * @param host {@code host}
     * @return 检查通过时返回 true
     */
    private boolean probe(HttpUrl host) {
        String timestamp = JmComicMobileProtocol.timestamp();
        Request request =
            JmComicMobileProtocol.request(host.newBuilder().addPathSegment("setting").build(), timestamp, "").build();
        try (Response response = http.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                return false;
            }
            JsonNode responseNode = jsonObjectMapper
                .readTree(JmComicHttp.readBytes(response.body(), JmComicMobileProtocol.MAX_METADATA_BYTES));
            return responseNode != null && responseNode.path("code").asInt() == 200 && JmComicMobileProtocol
                .decodeMetadata(jsonObjectMapper, responseNode.path("data").asText(), timestamp).isObject();
        } catch (IOException failure) {
            return false;
        }
    }
}
