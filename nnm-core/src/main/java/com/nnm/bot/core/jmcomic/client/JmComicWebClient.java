package com.nnm.bot.core.jmcomic.client;

import cn.hutool.core.util.StrUtil;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.response.PageResult;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.jmcomic.config.JmComicProperties;
import com.nnm.bot.core.jmcomic.constant.JmComicErrorCode;
import com.nnm.bot.core.jmcomic.model.JmComicAlbumDTO;
import com.nnm.bot.core.jmcomic.model.JmComicAlbumDTO.ChapterDTO;
import com.nnm.bot.core.jmcomic.model.JmComicCatalogDTO.ComicDTO;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Component;

/** 网页只读查询客户端，供目录、搜索及分类在移动端网络故障时回退。 */
@Component
public class JmComicWebClient {
    private static final int MAX_PAGE_BYTES = 4 * 1024 * 1024;
    private static final int MAX_REDIRECTS = 5;
    private static final String USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"
        + " (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";
    private static final Pattern ID = Pattern.compile("[0-9]{1,12}");
    private static final Pattern ALBUM_PATH = Pattern.compile("^/album/([0-9]{1,12})(?:/|$)");
    private static final Pattern CHAPTER_PATH = Pattern.compile("^/photo/([0-9]{1,12})(?:/|$)");
    private static final Pattern WRAPPED_HTML = Pattern.compile("base64DecodeUtf8\\(\"([A-Za-z0-9+/=]+)\"\\)");
    private static final Pattern LEADING_NUMBER = Pattern.compile("[0-9]{1,9}");

    /** 网页镜像及请求时限。 */
    @Resource
    private JmComicProperties jmComicProperties;

    private List<HttpUrl> origins;
    private OkHttpClient http;

    /** 初始化JM网页客户端使用的 HTTP 客户端与请求配置。 */
    @PostConstruct
    void initialize() {
        origins = jmComicProperties.getWebDomains().stream().map(JmComicHttp::origin).distinct().toList();
        http = JmComicHttp.client(jmComicProperties, jmComicProperties.getRequestTimeout()).build();
    }

    /** 取消JM网页客户端的在途请求并清空连接池。 */
    @PreDestroy
    void close() {
        http.dispatcher().cancelAll();
        http.connectionPool().evictAll();
    }

    /**
     * 从作品页读取作品和独立章节编号。
     *
     * @param id 作品编号
     * @return 经作品身份校验的目录
     * @throws BusinessException 网页不可访问或返回的作品无法确认
     */
    public JmComicAlbumDTO album(String id) {
        requireId(id);
        return parseAlbum(readPage(url -> url.addPathSegment("album").addPathSegment(id)), id);
    }

    /**
     * 查询网页搜索结果。
     *
     * @param keyword 关键词或作品编号
     * @param page 从 1 开始的页码
     * @return 作品摘要页
     */
    public PageResult<ComicDTO> searchComics(String keyword, int page) {
        String number = pageNumber(page);
        return parseListing(readPage(url -> url.addPathSegment("search").addPathSegment("photos")
            .addQueryParameter("main_tag", "0").addQueryParameter("search_query", keyword)
            .addQueryParameter("page", number).addQueryParameter("o", "mr").addQueryParameter("t", "a")), page);
    }

    /**
     * 查询网页中的分类列表。
     *
     * @param category 上游分类标识
     * @param page 从 1 开始的页码
     * @return 按网页排序的作品页
     */
    public PageResult<ComicDTO> comicsByCategory(String category, int page) {
        String number = pageNumber(page);
        return parseListing(readPage(url -> {
            url.addPathSegment("albums");
            if (StrUtil.isNotBlank(category) && !"0".equals(category)) {
                url.addPathSegment(category);
            }
            return url.addQueryParameter("page", number).addQueryParameter("o", "mr").addQueryParameter("t", "a");
        }), page);
    }

    /**
     * 读取页面。
     *
     * @param endpoint 端点
     * @return 文档
     */
    private Document readPage(UnaryOperator<HttpUrl.Builder> endpoint) {
        IOException unavailable = null;
        for (HttpUrl origin : origins) {
            try {
                return getPage(http, endpoint.apply(origin.newBuilder()).build(), origin);
            } catch (IOException failure) {
                unavailable = failure;
            }
        }
        throw new BusinessException(JmComicErrorCode.UPSTREAM_UNAVAILABLE, unavailable);
    }

    /**
     * 获取页面。
     *
     * @param okHttpClient {@code ok}HTTP客户端
     * @param page 页面
     * @param origin 源站
     * @return 文档
     * @throws IOException 发生读取、写入或传输错误
     */
    private static Document getPage(OkHttpClient okHttpClient, HttpUrl page, HttpUrl origin) throws IOException {
        try (Response response = execute(okHttpClient, request(page).build(), origin)) {
            if (!response.isSuccessful() || !isHtml(response.body())) {
                throw new IOException("JM web page HTTP " + response.code());
            }
            byte[] bytes = JmComicHttp.readBytes(response.body(), MAX_PAGE_BYTES);
            String location = response.request().url().toString();
            Document doc = Jsoup.parse(new ByteArrayInputStream(bytes), null, location);
            Matcher packed = WRAPPED_HTML.matcher(doc.html());
            if (!packed.find()) {
                return doc;
            }
            try {
                return Jsoup.parse(new String(Base64.getDecoder().decode(packed.group(1)), StandardCharsets.UTF_8),
                    location);
            } catch (IllegalArgumentException failure) {
                throw new IOException("JM HTML payload could not be decoded", failure);
            }
        }
    }

    /**
     * 执行响应。
     *
     * @param client 客户端
     * @param initial {@code initial}
     * @param origin 源站
     * @return 响应
     * @throws IOException 发生读取、写入或传输错误
     */
    private static Response execute(OkHttpClient client, Request initial, HttpUrl origin) throws IOException {
        Request request = initial;
        for (int index = 0; index <= MAX_REDIRECTS; index++) {
            Response response = client.newCall(request).execute();
            if (!response.isRedirect()) {
                return response;
            }
            try (response) {
                String location = response.header("Location");
                HttpUrl next = location == null ? null : request.url().resolve(location);
                if (next == null || JmComicHttp.hasCredentials(next) || !JmComicHttp.sameOrigin(origin, next)) {
                    throw new IOException("JM web redirect did not match its allowed origin");
                }
                request = request(next).build();
            }
        }
        throw new IOException("JM web redirect limit exceeded");
    }

    /**
     * 解析作品。
     *
     * @param document 文档
     * @param id 当前业务对象的唯一标识
     * @return JM作品
     */
    private static JmComicAlbumDTO parseAlbum(Document document, String id) {
        Element title = document.getElementById("book-name");
        Element idField = document.getElementById("album_id");
        String declared =
            idField == null ? idFromPath(HttpUrl.get(document.location()).encodedPath(), ALBUM_PATH) : idField.val();
        BusinessAssert.isTrue(title != null && StrUtil.isNotBlank(title.text()) && id.equals(declared),
            JmComicErrorCode.ALBUM_RESPONSE_MISSING);
        Map<String, ChapterDTO> chapters = new LinkedHashMap<>();
        for (Element link : document.select(".episode-list-box .episode-ul li a")) {
            String chapter = link.attr("data-album");
            if (!ID.matcher(chapter).matches()) {
                chapter = idFromLink(link, CHAPTER_PATH);
            }
            BusinessAssert.isTrue(chapter != null, JmComicErrorCode.ALBUM_RESPONSE_MISSING);
            Element order = link.selectFirst("span");
            String label = order == null ? "" : order.text();
            String titleText = StrUtil.trim(StrUtil.removePrefix(link.text(), label));
            chapters.putIfAbsent(chapter, new ChapterDTO(chapter, titleText, number(label, Integer.MAX_VALUE)));
        }
        List<ChapterDTO> ordered =
            chapters.values().stream().sorted(Comparator.comparingInt(ChapterDTO::order)).toList();
        return new JmComicAlbumDTO(id, title.text(), ordered);
    }

    /**
     * 解析挂单。
     *
     * @param document 文档
     * @param page 页面
     * @return 带总条目数的当前页结果
     */
    private static PageResult<ComicDTO> parseListing(Document document, int page) {
        String redirected = idFromPath(HttpUrl.get(document.location()).encodedPath(), ALBUM_PATH);
        Element heading = document.getElementById("book-name");
        if (redirected != null && heading != null) {
            return PageResult.of(List.of(new ComicDTO(redirected, heading.text())), 1, 1, 1);
        }
        Map<String, ComicDTO> rows = new LinkedHashMap<>();
        for (Element link : document.select(".thumb-overlay a[href], .thumb-overlay-albums a[href]")) {
            String id = idFromLink(link, ALBUM_PATH);
            Element image = link.selectFirst("img");
            String title = image == null ? link.text() : StrUtil.blankToDefault(image.attr("title"), image.attr("alt"));
            if (id != null && StrUtil.isNotBlank(title)) {
                rows.putIfAbsent(id, new ComicDTO(id, title));
            }
        }
        Element totalElement = document.selectFirst("span.text-white:matchesOwn(^\\d+\\+?$)");
        String total = totalElement == null ? "" : totalElement.text();
        BusinessAssert.isTrue(!rows.isEmpty() || totalElement != null, JmComicErrorCode.CATALOG_RESPONSE_INVALID);
        return PageResult.of(List.copyOf(rows.values()), page, rows.size(), Math.max(rows.size(), number(total, 0)));
    }

    /**
     * 返回标识来源链接。
     *
     * @param link 链接
     * @param route 路由
     * @return 标识来源链接文本
     */
    private static String idFromLink(Element link, Pattern route) {
        HttpUrl value = HttpUrl.parse(link.absUrl("href"));
        return value == null ? null : idFromPath(value.encodedPath(), route);
    }

    /**
     * 返回标识来源路径。
     *
     * @param path 路径
     * @param route 路由
     * @return 标识来源路径文本
     */
    private static String idFromPath(String path, Pattern route) {
        Matcher match = route.matcher(path);
        return match.find() ? match.group(1) : null;
    }

    /**
     * 计算或读取数值。
     *
     * @param text 文本
     * @param fallback 降级结果
     * @return 数值
     */
    private static int number(String text, int fallback) {
        Matcher match = LEADING_NUMBER.matcher(text);
        return match.find() ? Integer.parseInt(match.group()) : fallback;
    }

    /**
     * 返回页面数值。
     *
     * @param page 页面
     * @return 页面数值文本
     */
    private static String pageNumber(int page) {
        if (page < 1) {
            throw new IllegalArgumentException("JM 查询页码必须从 1 开始");
        }
        return Integer.toString(page);
    }

    /**
     * 校验必需的标识。
     *
     * @param id 当前业务对象的唯一标识
     */
    private static void requireId(String id) {
        BusinessAssert.isTrue(id != null && ID.matcher(id).matches(), JmComicErrorCode.INVALID_ALBUM_ID);
    }

    /**
     * request构建器。
     *
     * @param url URL
     * @return 构建器
     */
    private static Request.Builder request(HttpUrl url) {
        return new Request.Builder().url(url).header("User-Agent", USER_AGENT);
    }

    /**
     * 判断HTML是否成立。
     *
     * @param responseBody 响应体
     * @return HTML是否成立
     */
    private static boolean isHtml(ResponseBody responseBody) {
        MediaType type = responseBody == null ? null : responseBody.contentType();
        return type != null && ("html".equals(type.subtype()) || "xhtml+xml".equals(type.subtype()));
    }

}
