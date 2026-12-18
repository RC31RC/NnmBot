package com.nnm.bot.core.jmcomic.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.core.jmcomic.config.JmComicProperties;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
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
    private ObjectMapper objectMapper;

    private final ReentrantLock refreshLock = new ReentrantLock();
    private List<HttpUrl> configured;
    private List<HttpUrl> publishers;
    private volatile List<HttpUrl> available;
    /** 进程内最近验证的最高版本。刷新期间的登录请求无需等待探测结束。 */
    private volatile String appVersion;
    private OkHttpClient http;

    /** 初始化JM API镜像集合使用的 HTTP 客户端与请求配置。 */
    @PostConstruct
    void initialize() {
        configured = jmComicProperties.getApiDomains().stream().map(JmComicHttp::origin).distinct().toList();
        publishers =
            jmComicProperties.getApiDiscoveryUrls().stream().map(JmComicHttp::url).distinct().limit(2).toList();
        available = configured;
        appVersion = jmComicProperties.getAppVersion();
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

    /** 仅登录 POST 使用版本号，普通 GET 保持移动端协议的空版本字段。 */
    String appVersion() {
        return appVersion;
    }

    /** 镜像探活与阅读接口共用设置。忽略缺失、无效和比当前版本更低的值。 */
    synchronized void observeSettings(JsonNode settings) {
        String version = settings.path("jm3_version").asText("").trim();
        if (!JmComicProperties.isValidAppVersion(version) || version.equals(appVersion)) {
            return;
        }
        if (Arrays.compare(versionNumbers(version), versionNumbers(appVersion)) > 0) {
            log.info("JM 移动端登录版本更新 {} -> {}", appVersion, version);
            appVersion = version;
        }
    }

    /** 按主、次、修订版本的数值逐段比较。 */
    private static int[] versionNumbers(String version) {
        return Arrays.stream(version.split("\\.")).mapToInt(Integer::parseInt).toArray();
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
            List<HttpUrl> healthy =
                candidates.stream().limit(MAX_CANDIDATES).filter(host -> probe(host, http)).toList();
            // 全部短探针失败时只给上轮首选镜像一次常规请求预算，避免逐个镜像长时间占用刷新线程。
            Duration timeout = jmComicProperties.getRequestTimeout();
            if (healthy.isEmpty() && !available.isEmpty()
                && timeout.compareTo(jmComicProperties.getMirrorProbeTimeout()) > 0) {
                OkHttpClient settingsClient =
                    http.newBuilder().callTimeout(timeout).readTimeout(timeout).connectTimeout(timeout).build();
                probe(available.getFirst(), settingsClient);
            }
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
                    .decode(objectMapper, new String(raw, StandardCharsets.UTF_8), DIRECTORY_SALT).path("Server");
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
     * 匿名验证设置响应并更新移动端版本。
     *
     * @param host 待检查的镜像
     * @param settingsClient 带有本次超时预算的匿名客户端
     * @return 检查通过时返回 true
     */
    private boolean probe(HttpUrl host, OkHttpClient settingsClient) {
        String timestamp = JmComicMobileProtocol.timestamp();
        Request request =
            JmComicMobileProtocol.request(host.newBuilder().addPathSegment("setting").build(), timestamp, "").build();
        try (Response response = settingsClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                return false;
            }
            JsonNode responseNode =
                objectMapper.readTree(JmComicHttp.readBytes(response.body(), JmComicMobileProtocol.MAX_METADATA_BYTES));
            if (responseNode == null || responseNode.path("code").asInt() != 200) {
                return false;
            }
            JsonNode settings =
                JmComicMobileProtocol.decodeMetadata(objectMapper, responseNode.path("data").asText(), timestamp);
            if (!settings.isObject()) {
                return false;
            }
            observeSettings(settings);
            return true;
        } catch (IOException failure) {
            return false;
        }
    }
}
