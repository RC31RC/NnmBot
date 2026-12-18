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
import com.nnm.bot.core.jmcomic.model.JmComicPageDTO;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import okhttp3.Cookie;
import okhttp3.CookieJar;
import okhttp3.FormBody;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.springframework.stereotype.Component;

/** 每个应用实例共享的 JM 移动端客户端，管理连接、镜像选择和按需登录。 */
@Slf4j
@Component
public class JmComicClient {
    private static final Pattern PAGE_NAME = Pattern.compile("(?i)[a-z0-9_-]{1,128}[.](?:webp|jpe?g|png|gif|bmp)");
    private static final String SESSION_COOKIE = "AVS";

    /** 超时、镜像及可选整包访问账号。 */
    @Resource
    private JmComicProperties jmComicProperties;
    /** 应用共享 JSON 解析器。 */
    @Resource
    private ObjectMapper objectMapper;
    /** 可用镜像由后台探测和域名发布源共同维护。 */
    @Resource
    private JmComicApiMirrors jmComicApiMirrors;

    private JmComicCookieJar cookies;
    private final ConcurrentMap<HttpUrl, Session> sessions = new ConcurrentHashMap<>();
    private volatile HttpUrl preferredHost;
    private OkHttpClient http;

    /** 初始化JM客户端使用的 HTTP 客户端与请求配置。 */
    @PostConstruct
    void initialize() {
        cookies =
            new JmComicCookieJar(origin -> candidates().stream().anyMatch(url -> url.host().equals(origin.host())));
        http = JmComicHttp.client(jmComicProperties, jmComicProperties.getRequestTimeout()).cookieJar(cookies).build();
    }

    /** 取消JM客户端的在途请求并清空连接池。 */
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
        JsonNode jsonNode = readObject(url -> url.addPathSegment("album").addQueryParameter("id", id), false,
            JmComicErrorCode.ALBUM_RESPONSE_MISSING);
        if (!id.equals(jsonNode.path("id").asText()) || StrUtil.isBlank(jsonNode.path("name").asText())) {
            throw new BusinessException(JmComicErrorCode.ALBUM_RESPONSE_MISSING);
        }
        JsonNode seriesList = jsonNode.path("series");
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
        return new JmComicAlbumDTO(id, jsonNode.path("name").asText(), ordered);
    }

    /**
     * 查询一章的归属与页数，仅读取元数据。
     *
     * @param id 上游章节编号
     * @return 章节标识、作品归属及上游公布的页数
     */
    public JmComicChapterDTO chapter(String id) {
        JsonNode result = chapterMetadata(id);
        String albumId = result.path("series_id").asText();
        JsonNode images = result.path("images");
        return new JmComicChapterDTO(id, isId(albumId) && !"0".equals(albumId) ? albumId : id,
            result.path("name").asText(), images.isArray() ? images.size() : null);
    }

    /** 章节目录与逐页下载共用身份校验，只有下载时才展开页面清单。 */
    private JsonNode chapterMetadata(String id) {
        JsonNode chapter = readObject(url -> url.addPathSegment("chapter").addQueryParameter("id", id), false,
            JmComicErrorCode.CATALOG_RESPONSE_INVALID);
        BusinessAssert.isTrue(id.equals(chapter.path("id").asText()), JmComicErrorCode.CATALOG_RESPONSE_INVALID);
        return chapter;
    }

    /** 读取当前章节的阅读清单，按上游顺序生成地址，不接受服务端提供的任意路径。 */
    public List<JmComicPageDTO> readerPages(String chapterId) {
        JsonNode images = chapterMetadata(chapterId).path("images");
        BusinessAssert.isTrue(images.isArray() && !images.isEmpty(), JmComicErrorCode.PAGE_LIST_INVALID);
        BusinessAssert.isTrue(images.size() <= jmComicProperties.getMaxChapterPages(), JmComicErrorCode.CHAPTER_PAGE_LIMIT);
        Set<String> names = new HashSet<>();
        for (JsonNode image : images) {
            String filename = image.asText("");
            BusinessAssert.isTrue(PAGE_NAME.matcher(filename).matches() && names.add(filename),
                JmComicErrorCode.PAGE_LIST_INVALID);
        }
        JsonNode settings = readObject(url -> url.addPathSegment("setting"), false, JmComicErrorCode.PAGE_LIST_INVALID);
        jmComicApiMirrors.observeSettings(settings);
        HttpUrl origin;
        try {
            origin = JmComicHttp.origin(settings.path("img_host").asText("").trim());
        } catch (IllegalArgumentException failure) {
            throw new BusinessException(JmComicErrorCode.PAGE_LIST_INVALID, failure);
        }
        BusinessAssert.isTrue(origin.isHttps() || candidates().contains(origin), JmComicErrorCode.PAGE_LIST_INVALID);
        HttpUrl directory = origin.newBuilder().addPathSegments("media/photos").addPathSegment(chapterId).build();
        long number = Long.parseLong(chapterId);
        List<JmComicPageDTO> pages = new ArrayList<>(images.size());
        for (JsonNode image : images) {
            String filename = image.asText();
            pages.add(new JmComicPageDTO(directory.newBuilder().addPathSegment(filename).build(),
                JmComicMobileProtocol.pageSegments(number, filename)));
        }
        return List.copyOf(pages);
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
            .callTimeout(jmComicProperties.getWholeFileTimeout()).readTimeout(jmComicProperties.getWholeFileTimeout())
            .build();
    }

    /** 页面图片使用独立时限，复用连接池，不向图片域名发送登录 Cookie。 */
    OkHttpClient pageHttp() {
        return http.newBuilder().cookieJar(CookieJar.NO_COOKIES)
            .callTimeout(jmComicProperties.getPageTimeout()).readTimeout(jmComicProperties.getPageTimeout()).build();
    }

    /**
     * queryJSON节点。
     *
     * @param endpoint 端点
     * @return JSON节点
     */
    JsonNode query(UnaryOperator<HttpUrl.Builder> endpoint) {
        return read(endpoint, false, JmComicErrorCode.CATALOG_RESPONSE_INVALID);
    }

    /**
     * 读取对象。
     *
     * @param endpoint 端点
     * @param loginFirst 登录第一项
     * @param absent 缺失
     * @return JSON节点
     */
    private JsonNode readObject(UnaryOperator<HttpUrl.Builder> endpoint, boolean loginFirst, JmComicErrorCode absent) {
        JsonNode result = read(endpoint, loginFirst, absent);
        if (!result.isObject()) {
            throw new BusinessException(absent);
        }
        return result;
    }

    /**
     * 读取JSON节点。
     *
     * @param endpoint 端点
     * @param loginFirst 登录第一项
     * @param absent 缺失
     * @return JSON节点
     */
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

    /**
     * 读取{@code OnHost}。
     *
     * @param host {@code host}
     * @param url URL
     * @param loginFirst 登录第一项
     * @param absent 缺失
     * @return JSON节点
     * @throws IOException 发生读取、写入或传输错误
     */
    private JsonNode readOnHost(HttpUrl host, HttpUrl url, boolean loginFirst, JmComicErrorCode absent)
        throws IOException {
        if (StrUtil.isBlank(jmComicProperties.getUsername())) {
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

    /**
     * 刷新会话。
     *
     * @param host {@code host}
     * @param session 会话
     * @param generation {@code generation}
     * @throws IOException 发生读取、写入或传输错误
     */
    private void refreshSession(HttpUrl host, Session session, long generation) throws IOException {
        session.lock.lock();
        try {
            if (session.generation != generation) {
                return;
            }
            FormBody form = new FormBody.Builder().add("username", jmComicProperties.getUsername())
                .add("password", jmComicProperties.getPassword()).build();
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

    /**
     * 返回交易。
     *
     * @param url URL
     * @param form {@code form}
     * @param absent 缺失
     * @return JSON节点
     * @throws IOException 发生读取、写入或传输错误
     */
    private JsonNode exchange(HttpUrl url, FormBody form, JmComicErrorCode absent) throws IOException {
        String timestamp = JmComicMobileProtocol.timestamp();
        String version = form == null ? "" : jmComicApiMirrors.appVersion();
        Request.Builder builder = JmComicMobileProtocol.request(url, timestamp, version);
        if (form != null) {
            builder.post(form);
        }
        try (Response response = http.newCall(builder.build()).execute()) {
            ResponseBody responseBody = response.body();
            MediaType contentType = responseBody == null ? null : responseBody.contentType();
            if (!response.isSuccessful() && (form != null || absent == JmComicErrorCode.ARCHIVE_UNAVAILABLE)) {
                log.warn("JM 上游请求失败 阶段={} HTTP={} HTML={} 登录版本={}", form == null ? "地址签发" : "登录",
                    response.code(), contentType != null && "html".equals(contentType.subtype()),
                    form == null ? "无" : version);
            }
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
            if (!response.isSuccessful() || responseBody == null) {
                throw new IOException("JM metadata HTTP " + response.code());
            }
            JsonNode envelope = objectMapper
                .readTree(JmComicHttp.readBytes(responseBody, JmComicMobileProtocol.MAX_METADATA_BYTES));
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
            JsonNode payload =
                JmComicMobileProtocol.decodeMetadata(objectMapper, envelope.path("data").asText(), timestamp);
            if (requiresLogin(payload.path("msg").asText())) {
                throw new BusinessException(JmComicErrorCode.AUTHENTICATION_REQUIRED);
            }
            return payload;
        }
    }

    /**
     * 判断当前策略是否需要登录。
     *
     * @param message 消息
     * @return 当前策略是否需要登录
     */
    private static boolean requiresLogin(String message) {
        return StrUtil.containsAny(message, "請先登入", "请先登入", "請先登錄", "请先登录", "請登入", "请登录", "未登入", "未登录", "登入會員後",
            "登录会员后");
    }

    /**
     * 返回符合当前条件的候选项集合。
     *
     * @return 匹配到的HTTP URL列表
     */
    private List<HttpUrl> candidates() {
        return jmComicApiMirrors.candidates();
    }

    /**
     * 判断标识是否成立。
     *
     * @param value 本次操作接收的值
     * @return 标识是否成立
     */
    private static boolean isId(String value) {
        return value.matches("[0-9]{1,12}");
    }

    /** 单个上游镜像的登录代次。 */
    private static final class Session {
        private final ReentrantLock lock = new ReentrantLock();
        private volatile long generation;
    }

}
