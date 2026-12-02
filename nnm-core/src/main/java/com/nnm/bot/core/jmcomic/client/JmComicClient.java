package com.nnm.bot.core.jmcomic.client;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.jmcomic.config.JmComicProperties;
import com.nnm.bot.core.jmcomic.constant.JmComicErrorCode;
import com.nnm.bot.core.jmcomic.model.JmComicAlbumDTO;
import com.nnm.bot.core.jmcomic.model.JmComicAlbumDTO.ChapterDTO;
import com.nnm.bot.core.jmcomic.model.JmComicChapterDTO;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.UnaryOperator;
import okhttp3.Cookie;
import okhttp3.FormBody;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.springframework.stereotype.Component;

/** 每个应用实例共享的 JM 移动端客户端，管理连接、镜像选择和按需登录。 */
@Component
public class JmComicClient {
    private static final String SESSION_COOKIE = "AVS";

    /** 超时、镜像及可选整包访问账号。 */
    @Resource
    private JmComicProperties properties;
    /** 应用共享 JSON 解析器。 */
    @Resource
    private ObjectMapper json;
    /** 可用镜像由后台探测和域名发布源共同维护。 */
    @Resource
    private JmComicApiMirrors mirrors;

    private JmComicCookieJar cookies;
    private final ConcurrentMap<HttpUrl, Session> sessions = new ConcurrentHashMap<>();
    private volatile HttpUrl preferredHost;
    private OkHttpClient http;

    @PostConstruct
    void initialize() {
        cookies =
            new JmComicCookieJar(origin -> candidates().stream().anyMatch(url -> url.host().equals(origin.host())));
        http = JmComicHttp.client(properties, properties.getRequestTimeout()).cookieJar(cookies).build();
    }

    @PreDestroy
    void close() {
        http.dispatcher().cancelAll();
        http.connectionPool().evictAll();
    }

    /**
     * 查询专辑及独立章节编号。
     *
     * @param id 合法的作品编号
     * @return 章节按上游序号排序的专辑
     */
    public JmComicAlbumDTO album(String id) {
        JsonNode result = readObject(url -> url.addPathSegment("album").addQueryParameter("id", id), false,
            JmComicErrorCode.ALBUM_RESPONSE_MISSING);
        if (!id.equals(result.path("id").asText()) || StrUtil.isBlank(result.path("name").asText())) {
            throw new BusinessException(JmComicErrorCode.ALBUM_RESPONSE_MISSING);
        }
        JsonNode seriesList = result.path("series");
        if (!seriesList.isMissingNode() && !seriesList.isNull() && !seriesList.isArray()) {
            throw new BusinessException(JmComicErrorCode.ALBUM_RESPONSE_MISSING);
        }
        Map<String, ChapterDTO> chapters = new LinkedHashMap<>();
        for (JsonNode series : seriesList) {
            String chapterId = series.path("id").asText();
            if (!JmComicClient.isId(chapterId)) {
                throw new BusinessException(JmComicErrorCode.ALBUM_RESPONSE_MISSING);
            }
            chapters.putIfAbsent(chapterId,
                new ChapterDTO(chapterId, series.path("name").asText(), series.path("sort").asInt(Integer.MAX_VALUE)));
        }
        List<ChapterDTO> ordered =
            chapters.values().stream().sorted(Comparator.comparingInt(ChapterDTO::order)).toList();
        return new JmComicAlbumDTO(id, result.path("name").asText(), ordered);
    }

    /**
     * 查询一章的归属与页数，仅读取元数据。
     *
     * @param id 上游章节编号
     * @return 章节标识、作品归属及上游公布的页数
     */
    public JmComicChapterDTO chapter(String id) {
        JsonNode result = readObject(url -> url.addPathSegment("chapter").addQueryParameter("id", id), false,
            JmComicErrorCode.CATALOG_RESPONSE_INVALID);
        BusinessAssert.isTrue(id.equals(result.path("id").asText()), JmComicErrorCode.CATALOG_RESPONSE_INVALID);
        String albumId = result.path("series_id").asText();
        JsonNode images = result.path("images");
        return new JmComicChapterDTO(id, isId(albumId) && !"0".equals(albumId) ? albumId : id,
            result.path("name").asText(), images.isArray() ? images.size() : null);
    }

    /**
     * 获取指定编号的单个上游文件地址。当前响应只声明一个下载地址。
     *
     * @param id 上游下载编号
     * @return 整包文件地址
     */
    public HttpUrl archive(String id) {
        JsonNode result = readObject(url -> url.addPathSegment("album_download_2").addPathSegment(id), true,
            JmComicErrorCode.ARCHIVE_UNAVAILABLE);
        String link = StrUtil.trim(result.path("download_url").asText());
        HttpUrl url = HttpUrl.parse(StrUtil.startWith(link, "//") ? "https:" + link : link);
        if (url == null || JmComicHttp.hasCredentials(url)) {
            throw new BusinessException(JmComicErrorCode.ARCHIVE_UNAVAILABLE);
        }
        if (url.isHttps() || candidates().stream().anyMatch(host -> JmComicHttp.sameOrigin(host, url))) {
            return url;
        }
        // 上游有时为同一 CDN 资源返回 HTTP 地址，保留签发的路径与参数并使用 TLS 下载。
        if (url.port() == 80) {
            return url.newBuilder().scheme("https").port(443).build();
        }
        throw new BusinessException(JmComicErrorCode.ARCHIVE_UNAVAILABLE);
    }

    /**
     * 在同一代理、连接池和 Cookie 作用域上建立长下载客户端。
     *
     * @return 支持同协议文件重定向的客户端
     */
    public OkHttpClient archiveHttp() {
        return http.newBuilder().followRedirects(true).followSslRedirects(false)
            .callTimeout(properties.getWholeFileTimeout()).readTimeout(properties.getWholeFileTimeout()).build();
    }

    JsonNode query(UnaryOperator<HttpUrl.Builder> endpoint) {
        return read(endpoint, false, JmComicErrorCode.CATALOG_RESPONSE_INVALID);
    }

    private JsonNode readObject(UnaryOperator<HttpUrl.Builder> endpoint, boolean loginFirst, JmComicErrorCode absent) {
        JsonNode result = read(endpoint, loginFirst, absent);
        if (!result.isObject()) {
            throw new BusinessException(absent);
        }
        return result;
    }

    private JsonNode read(UnaryOperator<HttpUrl.Builder> endpoint, boolean loginFirst, JmComicErrorCode absent) {
        List<HttpUrl> candidates = new ArrayList<>(candidates());
        sessions.keySet().retainAll(candidates);
        cookies.retainHosts(candidates.stream().map(HttpUrl::host).collect(Collectors.toSet()));
        HttpUrl preferred = preferredHost;
        if (preferred != null && candidates.remove(preferred)) {
            candidates.addFirst(preferred);
        }
        IOException unavailable = null;
        for (HttpUrl host : candidates) {
            HttpUrl url = endpoint.apply(host.newBuilder()).build();
            try {
                JsonNode value = readOnHost(host, url, loginFirst, absent);
                preferredHost = host;
                return value;
            } catch (IOException failure) {
                unavailable = failure;
            }
        }
        throw new BusinessException(JmComicErrorCode.UPSTREAM_UNAVAILABLE, unavailable);
    }

    private JsonNode readOnHost(HttpUrl host, HttpUrl url, boolean loginFirst, JmComicErrorCode absent)
        throws IOException {
        if (StrUtil.isBlank(properties.getUsername())) {
            return exchange(url, null, absent);
        }
        Session session = sessions.computeIfAbsent(host, ignored -> new Session());
        // 过期并发请求共享同一次重登，登录期间不持有下载许可之外的业务事务。
        long generation = session.generation;
        if (generation == 0 && loginFirst) {
            refreshSession(host, session, generation);
            generation = session.generation;
        }
        try {
            return exchange(url, null, absent);
        } catch (BusinessException failure) {
            if (failure.getCode() != JmComicErrorCode.AUTHENTICATION_REQUIRED.getCode()) {
                throw failure;
            }
            refreshSession(host, session, generation);
            return exchange(url, null, absent);
        }
    }

    private void refreshSession(HttpUrl host, Session session, long generation) throws IOException {
        session.lock.lock();
        try {
            if (session.generation != generation) {
                return;
            }
            FormBody form = new FormBody.Builder().add("username", properties.getUsername())
                .add("password", properties.getPassword()).build();
            HttpUrl url = host.newBuilder().addPathSegment("login").build();
            JsonNode result = exchange(url, form, JmComicErrorCode.AUTHENTICATION_REQUIRED);
            String token = result.path("s").asText();
            if (StrUtil.isBlank(token) || token.length() > 512
                || token.chars().anyMatch(value -> value <= 32 || value >= 127 || value == 59)) {
                throw new BusinessException(JmComicErrorCode.AUTHENTICATION_REQUIRED);
            }
            Cookie.Builder cookie =
                new Cookie.Builder().name(SESSION_COOKIE).value(token).hostOnlyDomain(host.host()).path("/").httpOnly();
            if (host.isHttps()) {
                cookie.secure();
            }
            cookies.saveFromResponse(host, List.of(cookie.build()));
            ++session.generation;
        } finally {
            session.lock.unlock();
        }
    }

    private JsonNode exchange(HttpUrl url, FormBody form, JmComicErrorCode absent) throws IOException {
        String timestamp = JmComicMobileProtocol.timestamp();
        String version = form == null ? "" : properties.getAppVersion();
        Request.Builder request = JmComicMobileProtocol.request(url, timestamp, version);
        if (form != null) {
            request.post(form);
        }
        try (Response response = http.newCall(request.build()).execute()) {
            ResponseBody body = response.body();
            MediaType contentType = body == null ? null : body.contentType();
            if (!response.isSuccessful() && contentType != null && "html".equals(contentType.subtype())) {
                // 镜像网关错误页与 JM 的账号及资源状态无关，交给镜像切换。
                throw new IOException("JM mirror returned an HTML error page, HTTP " + response.code());
            }
            if (response.code() == 401 || response.code() == 403) {
                throw new BusinessException(JmComicErrorCode.AUTHENTICATION_REQUIRED);
            }
            if (response.code() == 404) {
                throw new BusinessException(absent);
            }
            if (!response.isSuccessful() || body == null) {
                throw new IOException("JM metadata HTTP " + response.code());
            }
            JsonNode envelope = json.readTree(JmComicHttp.readBytes(body, JmComicMobileProtocol.MAX_METADATA_BYTES));
            if (envelope == null || !envelope.isObject()) {
                throw new IOException("JM metadata envelope is missing");
            }
            int code = envelope.path("code").asInt();
            if (code != 200) {
                String error = envelope.path("errorMsg").asText() + envelope.path("data").asText();
                if (code == 401 || code == 403 || requiresLogin(error)) {
                    throw new BusinessException(JmComicErrorCode.AUTHENTICATION_REQUIRED);
                }
                if (code >= 500 || code == 0) {
                    throw new IOException("JM metadata API " + code);
                }
                throw new BusinessException(absent);
            }
            JsonNode payload = JmComicMobileProtocol.decodeMetadata(json, envelope.path("data").asText(), timestamp);
            if (requiresLogin(payload.path("msg").asText())) {
                throw new BusinessException(JmComicErrorCode.AUTHENTICATION_REQUIRED);
            }
            return payload;
        }
    }

    private static boolean requiresLogin(String message) {
        return StrUtil.containsAny(message, "請先登入", "请先登入", "請先登錄", "请先登录", "請登入", "请登录", "未登入", "未登录", "登入會員後",
            "登录会员后");
    }

    private List<HttpUrl> candidates() {
        return mirrors.candidates();
    }

    private static boolean isId(String value) {
        return value.matches("[0-9]{1,12}");
    }

    /** 单个上游镜像的登录代次。 */
    private static final class Session {
        private final ReentrantLock lock = new ReentrantLock();
        private volatile long generation;
    }

}
