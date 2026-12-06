package com.nnm.bot.core.jmcomic.client;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.response.PageResult;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.jmcomic.config.JmComicProperties;
import com.nnm.bot.core.jmcomic.constant.JmComicErrorCode;
import com.nnm.bot.core.jmcomic.model.JmComicAlbumDTO;
import com.nnm.bot.core.jmcomic.model.JmComicCatalogDTO.CategoryDTO;
import com.nnm.bot.core.jmcomic.model.JmComicCatalogDTO.ComicDTO;
import com.nnm.bot.core.jmcomic.model.JmComicCatalogDTO.CreatorDTO;
import com.nnm.bot.core.jmcomic.model.JmComicCatalogDTO.CreatorWorkDTO;
import com.nnm.bot.core.jmcomic.model.JmComicCatalogDTO.CreatorWorkDetailDTO;
import com.nnm.bot.core.jmcomic.model.JmComicCatalogDTO.NovelChapterDTO;
import com.nnm.bot.core.jmcomic.model.JmComicCatalogDTO.NovelDTO;
import com.nnm.bot.core.jmcomic.model.JmComicCatalogDTO.NovelDetailDTO;
import com.nnm.bot.core.jmcomic.model.JmComicCatalogDTO.NovelSectionDTO;
import com.nnm.bot.core.jmcomic.model.JmComicChapterDTO;
import jakarta.annotation.Resource;
import java.time.Instant;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.StreamSupport;
import okhttp3.HttpUrl;
import org.springframework.stereotype.Component;

/** JM 站内搜索、分类、推荐、小说和创作者的只读查询。 */
@Component
public class JmComicCatalogClient {
    private static final String LATEST_ORDER = "mr";

    /** 复用移动端客户端的会话、代理及镜像选择。 */
    @Resource
    private JmComicClient jmComicClient;
    /** 移动端暂时不可访问时提供经过身份校验的网页查询。 */
    @Resource
    private JmComicWebClient jmComicWebClient;
    /** 控制 JM 查询的启用状态。 */
    @Resource
    private JmComicProperties jmComicProperties;

    /**
     * 查询作品目录。移动端网络故障时可使用网页目录。
     *
     * @param id 作品编号
     * @return 带章节身份及阅读顺序的作品
     */
    public JmComicAlbumDTO album(String id) {
        checkEnabled();
        return preferMobile(() -> jmComicClient.album(id), () -> jmComicWebClient.album(id));
    }

    /**
     * 查询独立章节的元数据。
     *
     * @param id 章节编号
     * @return 章节所属作品和作品公布的页数
     */
    public JmComicChapterDTO chapter(String id) {
        checkEnabled();
        return jmComicClient.chapter(id);
    }

    /**
     * 在漫画目录中按关键字搜索。
     *
     * @param keyword 查询词
     * @param page 从 1 开始的页码
     * @return 摘要列表及上游总数
     */
    public PageResult<ComicDTO> searchComics(String keyword, int page) {
        return preferMobile(() -> searchComicsFromMobile(keyword, page),
            () -> jmComicWebClient.searchComics(keyword, page));
    }

    /**
     * 搜索{@code Comics}来源移动端。
     *
     * @param keyword 关键词
     * @param page 页面
     * @return 带总条目数的当前页结果
     */
    private PageResult<ComicDTO> searchComicsFromMobile(String keyword, int page) {
        JsonNode jsonNode = query(url -> url.addPathSegment("search").addQueryParameter("main_tag", "0")
            .addQueryParameter("search_query", keyword).addQueryParameter("page", pageNumber(page))
            .addQueryParameter("o", LATEST_ORDER).addQueryParameter("t", "a"));
        String redirect = jsonNode.path("redirect_aid").asText();
        if (StrUtil.isNotBlank(redirect)) {
            return PageResult.of(List.of(new ComicDTO(redirect, "")), 1, 1, 1);
        }
        return page(jsonNode, "content", page, JmComicCatalogClient::comic);
    }

    /**
     * 查询漫画分类和子分类。
     *
     * @return 上游分类顺序
     */
    public List<CategoryDTO> categories() {
        return items(query(url -> url.addPathSegment("categories")).path("categories"),
            category -> new CategoryDTO(required(category, "id"), required(category, "name"),
                required(category, "slug"),
                optionalItems(category.path("sub_categories"), child -> new CategoryDTO(required(child, "CID"),
                    required(child, "name"), required(child, "slug"), List.of()))));
    }

    /**
     * 查询选定分类内的漫画。
     *
     * @param slug 分类标识
     * @param page 从 1 开始的页码
     * @return 按上架时间排序的摘要页
     */
    public PageResult<ComicDTO> comicsByCategory(String slug, int page) {
        return preferMobile(() -> comicsByCategoryFromMobile(slug, page),
            () -> jmComicWebClient.comicsByCategory(slug, page));
    }

    /**
     * 返回{@code comics}按分类来源移动端。
     *
     * @param slug 路由短名
     * @param page 页面
     * @return 带总条目数的当前页结果
     */
    private PageResult<ComicDTO> comicsByCategoryFromMobile(String slug, int page) {
        JsonNode result = query(
            url -> url.addPathSegment("categories").addPathSegment("filter").addQueryParameter("page", pageNumber(page))
                .addQueryParameter("order", "").addQueryParameter("c", slug).addQueryParameter("o", LATEST_ORDER));
        return page(result, "content", page, JmComicCatalogClient::comic);
    }

    /**
     * 查询漫画推荐。
     *
     * @return 上游返回的随机推荐列表
     */
    public List<ComicDTO> recommendations() {
        return items(query(url -> url.addPathSegment("random_recommend")), JmComicCatalogClient::comic);
    }

    /**
     * 按上游排序条件浏览小说列表。
     *
     * @param order 上游排序标识，空值使用服务端默认
     * @return 本次返回的小说摘要和总数
     */
    public PageResult<NovelDTO> novels(String order) {
        JsonNode result = query(url -> url.addPathSegment("novels").addQueryParameter("o", StrUtil.nullToEmpty(order))
            .addQueryParameter("t", Long.toString(Instant.now().getEpochSecond())));
        return page(result, "list", 1, JmComicCatalogClient::novel);
    }

    /**
     * 搜索小说。
     *
     * @param keyword 查询词
     * @return 小说摘要和总数
     */
    public PageResult<NovelDTO> searchNovels(String keyword) {
        JsonNode result = query(url -> url.addPathSegment("search_novels").addQueryParameter("search_query", keyword));
        return page(result, "list", 1, JmComicCatalogClient::novel);
    }

    /**
     * 查询小说详情及目录。
     *
     * @param id 小说编号
     * @return 作品资料与章节
     */
    public NovelDetailDTO novelDetail(String id) {
        JsonNode result = query(url -> url.addPathSegment("novel").addQueryParameter("nid", id));
        return new NovelDetailDTO(novel(result), result.path("description").asText(),
            optionalItems(result.path("series"),
                section -> new NovelSectionDTO(
                    requireText(StrUtil.blankToDefault(section.path("NCID").asText(), section.path("id").asText())),
                    StrUtil.blankToDefault(section.path("title").asText(), section.path("name").asText()),
                    section.path("sort").asInt())));
    }

    /**
     * 查询小说一章中账号有权读取的内容。
     *
     * @param id 小说章节编号
     * @param language 上游语言标识，空值使用服务端默认
     * @return 小说章节
     */
    public NovelChapterDTO novelChapter(String id, String language) {
        JsonNode result = query(url -> url.addPathSegment("novelchapters").addQueryParameter("ncid", id)
            .addQueryParameter("lang", StrUtil.nullToEmpty(language)));
        return new NovelChapterDTO(required(result, "ncid"), required(result, "nid"),
            StrUtil.blankToDefault(result.path("title").asText(), result.path("name").asText()),
            result.path("content").asText());
    }

    /**
     * 浏览或搜索创作者。
     *
     * @param keyword 查询词，空值浏览作者目录
     * @param page 从 1 开始的页码
     * @return 创作者摘要页
     */
    public PageResult<CreatorDTO> creators(String keyword, int page) {
        JsonNode result = query(url -> url.addPathSegment("creator_author").addQueryParameter("page", pageNumber(page))
            .addQueryParameter("search_query", StrUtil.nullToEmpty(keyword)));
        return page(result.path("data"), "content", page, author -> new CreatorDTO(required(author, "id"),
            requireText(StrUtil.blankToDefault(author.path("author_name").asText(), author.path("name").asText()))));
    }

    /**
     * 浏览或搜索创作者作品。
     *
     * @param keyword 查询词，空值浏览作品
     * @param page 从 1 开始的页码
     * @return 作品摘要页
     */
    public PageResult<CreatorWorkDTO> creatorWorks(String keyword, int page) {
        JsonNode result = query(url -> url.addPathSegment("creator_work").addQueryParameter("page", pageNumber(page))
            .addQueryParameter("search_value", StrUtil.nullToEmpty(keyword)));
        return page(result.path("data"), "content", page, JmComicCatalogClient::creatorWork);
    }

    /**
     * 查询指定创作者的作品。
     *
     * @param creatorId 创作者编号
     * @param page 从 1 开始的页码
     * @return 此页返回的关联作品
     */
    public List<CreatorWorkDTO> worksByCreator(String creatorId, int page) {
        JsonNode result = query(url -> url.addPathSegment("creator_author_work").addQueryParameter("id", creatorId)
            .addQueryParameter("page", pageNumber(page)));
        return items(result.path("data").path("related_works"), JmComicCatalogClient::creatorWork);
    }

    /**
     * 查询创作者作品信息与关联作品。
     *
     * @param id 作品编号
     * @return 作品详情
     */
    public CreatorWorkDetailDTO creatorWork(String id) {
        JsonNode result =
            query(url -> url.addPathSegment("creator_work_info").addQueryParameter("id", id)).path("data");
        return new CreatorWorkDetailDTO(
            new CreatorWorkDTO(id, required(result, "work_title"), result.path("author_name").asText()),
            result.path("work_date").asText(),
            optionalItems(result.path("related_works"), JmComicCatalogClient::creatorWork));
    }

    /**
     * queryJSON节点。
     *
     * @param endpoint 端点
     * @return JSON节点
     */
    private JsonNode query(UnaryOperator<HttpUrl.Builder> endpoint) {
        checkEnabled();
        return jmComicClient.query(endpoint);
    }

    /** 校验启用。 */
    private void checkEnabled() {
        BusinessAssert.isTrue(jmComicProperties.isEnabled(), JmComicErrorCode.DISABLED);
    }

    /**
     * 返回{@code prefer}移动端。
     *
     * @param mobile 移动端
     * @param fallback 降级结果
     * @return T
     */
    private <T> T preferMobile(Supplier<T> mobile, Supplier<T> fallback) {
        try {
            return mobile.get();
        } catch (BusinessException failure) {
            if (failure.getCode() != JmComicErrorCode.UPSTREAM_UNAVAILABLE.getCode()) {
                throw failure;
            }
            try {
                return fallback.get();
            } catch (BusinessException webFailure) {
                webFailure.addSuppressed(failure);
                throw webFailure;
            }
        }
    }

    /**
     * 返回漫画。
     *
     * @param row 当前操作使用的JSON节点
     * @return 漫画
     */
    private static ComicDTO comic(JsonNode row) {
        return new ComicDTO(required(row, "id"), required(row, "name"));
    }

    /**
     * 返回{@code novel}。
     *
     * @param row 当前操作使用的JSON节点
     * @return {@code Novel}
     */
    private static NovelDTO novel(JsonNode row) {
        return new NovelDTO(required(row, "id"), required(row, "name"), row.path("author").asText());
    }

    /**
     * 返回{@code creator}工作项。
     *
     * @param row 当前操作使用的JSON节点
     * @return {@code Creator}工作项
     */
    private static CreatorWorkDTO creatorWork(JsonNode row) {
        return new CreatorWorkDTO(required(row, "id"),
            requireText(StrUtil.blankToDefault(row.path("name").asText(), row.path("work_title").asText())),
            row.path("author_name").asText());
    }

    /**
     * 返回页面。
     *
     * @param payload 载荷
     * @param field 字段
     * @param page 页面
     * @param map 映射表
     * @return 带总条目数的当前页结果
     */
    private static <T> PageResult<T> page(JsonNode payload, String field, int page, Function<JsonNode, T> map) {
        List<T> rows = items(payload.path(field), map);
        return PageResult.of(rows, page, rows.size(), Math.max(rows.size(), payload.path("total").asLong()));
    }

    /**
     * 返回符合当前条件的{@code optional}条目集合。
     *
     * @param array {@code array}
     * @param map 映射表
     * @return 匹配到的T列表
     */
    private static <T> List<T> optionalItems(JsonNode array, Function<JsonNode, T> map) {
        return array.isMissingNode() || array.isNull() ? List.of() : items(array, map);
    }

    /**
     * 返回符合当前条件的条目集合。
     *
     * @param array {@code array}
     * @param map 映射表
     * @return 匹配到的T列表
     */
    private static <T> List<T> items(JsonNode array, Function<JsonNode, T> map) {
        if (!array.isArray()) {
            throw new BusinessException(JmComicErrorCode.CATALOG_RESPONSE_INVALID);
        }
        return StreamSupport.stream(array.spliterator(), false).map(map).toList();
    }

    /**
     * 返回必需的。
     *
     * @param row 当前操作使用的JSON节点
     * @param field 字段
     * @return 必需的文本
     */
    private static String required(JsonNode row, String field) {
        return requireText(row.path(field).asText());
    }

    /**
     * 校验必需的文本。
     *
     * @param value 接受本次校验或规范化的值
     * @return 必需文本文本
     */
    private static String requireText(String value) {
        BusinessAssert.isTrue(StrUtil.isNotBlank(value), JmComicErrorCode.CATALOG_RESPONSE_INVALID);
        return value;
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
}
