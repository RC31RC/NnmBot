package com.nnm.bot.warframe.runtime.client.market;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.MarketErrorCode;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.AuctionType;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.AuctionPriceSort;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.RivenMasteryWindow;
import cn.hutool.core.collection.CollUtil;
import com.nnm.bot.common.http.HttpClient.HttpResult;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.http.HttpClient;
import com.nnm.bot.warframe.runtime.client.market.exchange.WarframeMarketV1HttpExchange;
import com.nnm.bot.warframe.runtime.client.market.exchange.WarframeMarketV2HttpExchange;
import com.nnm.bot.warframe.runtime.config.market.WarframeMarketApiProperties;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * Warframe Market HTTP 客户端。
 *
 * <p>
 * v1 和 v2 是同一站点的两套协议，不应与 Warframe 官方 API 共用客户端。 具体响应 JSON 的解析由应用层 Market Service 负责。
 * </p>
 */
@Slf4j
@Component
public class WarframeMarketApiClient {

    @Resource
    private HttpClient httpClient;
    @Resource
    private WarframeMarketV1HttpExchange v1HttpExchange;
    @Resource
    private WarframeMarketV2HttpExchange v2HttpExchange;
    /** 声明 Warframe Market 接口版本、地址和请求头。 */
    @Resource
    private WarframeMarketApiProperties warframeMarketApiProperties;

    /**
     * 校验当前配置的必要字段与资源边界。
     */
    @PostConstruct
    void validateProperties() {
        warframeMarketApiProperties.validate();
    }

    /**
     * 获取市场订单结果。
     *
     * @param itemUrlName 物品地址名称。
     * @return HTTP结果对象。
     */
    public HttpClient.HttpResult fetchMarketOrdersResult(String itemUrlName) {
        return fetchMarketOrdersResult(itemUrlName, warframeMarketApiProperties.getPlatform());
    }

    /**
     * 获取市场订单结果。
     *
     * @param itemUrlName 物品地址名称。
     * @param platform 市场或官方接口使用的平台代码。
     * @return HTTP结果对象。
     */
    public HttpClient.HttpResult fetchMarketOrdersResult(String itemUrlName, String platform) {
        String requestPlatform = CharSequenceUtil.isBlank(platform) ? warframeMarketApiProperties.getPlatform()
            : CharSequenceUtil.trim(platform).toLowerCase(Locale.ROOT);
        boolean v2 = "v2".equalsIgnoreCase(warframeMarketApiProperties.getVersion());
        String path = v2 ? "/orders/item/" + itemUrlName : "/items/" + itemUrlName + "/orders";
        if (v2) {
            return execute(buildUrl(warframeMarketApiProperties.getV2BaseUrl(), path), "v2", itemUrlName,
                () -> v2HttpExchange.fetchOrders(itemUrlName, requestPlatform,
                    warframeMarketApiProperties.getLanguage(), warframeMarketApiProperties.getUserAgent(),
                    authorization()));
        }
        return execute(buildUrl(warframeMarketApiProperties.getV1BaseUrl(), path), "v1", itemUrlName,
            () -> v1HttpExchange.fetchOrders(itemUrlName, requestPlatform, warframeMarketApiProperties.getLanguage(),
                warframeMarketApiProperties.getUserAgent(), authorization()));
    }

    /**
     * 目录接口固定使用 v2，因为完整物品模型和目录集合只在新协议中定义。
     *
     * @param slug 市场物品的地址标识。
     * @return HTTP结果对象。
     */
    public HttpClient.HttpResult fetchMarketItemResult(String slug) {
        return executeV2("/items/" + slug, "item " + slug,
            () -> v2HttpExchange.fetchItem(slug, warframeMarketApiProperties.getPlatform(),
                warframeMarketApiProperties.getLanguage(), warframeMarketApiProperties.getUserAgent(),
                authorization()));
    }

    /**
     * 获取市场物品集合结果。
     *
     * @param slug 市场物品的地址标识。
     * @return HTTP结果对象。
     */
    public HttpClient.HttpResult fetchMarketItemSetResult(String slug) {
        return executeV2("/items/" + slug + "/set", "item set " + slug,
            () -> v2HttpExchange.fetchItemSet(slug, warframeMarketApiProperties.getPlatform(),
                warframeMarketApiProperties.getLanguage(), warframeMarketApiProperties.getUserAgent(),
                authorization()));
    }

    /**
     * 获取市场物品结果。
     *
     * @return HTTP结果对象。
     */
    public HttpClient.HttpResult fetchMarketItemsResult() {
        return executeV2("/items", "items", () -> v2HttpExchange.fetchItems(warframeMarketApiProperties.getPlatform(),
            warframeMarketApiProperties.getLanguage(), warframeMarketApiProperties.getUserAgent(), authorization()));
    }

    /**
     * 与参考项目一致，按拍卖类型读取独立目录，不从物品名称猜测武器 slug。
     *
     * @param type 目标业务类型。
     * @return HTTP结果对象。
     */
    public HttpClient.HttpResult fetchAuctionWeaponsResult(String type) {
        if (!AuctionType.supports(type)) {
            throw new BusinessException(MarketErrorCode.UNSUPPORTED_AUCTION_TYPE);
        }
        return executeV2("/" + type + "/weapons", type + " weapons",
            () -> v2HttpExchange.fetchAuctionWeapons(type, warframeMarketApiProperties.getPlatform(),
                warframeMarketApiProperties.getLanguage(), warframeMarketApiProperties.getUserAgent(),
                authorization()));
    }

    /**
     * 统计接口目前仍由 v1 提供，和 v2 订单接口分开管理。
     *
     * @return HTTP结果对象。
     */
    public HttpClient.HttpResult fetchDucatsResult() {
        return executeV1("/tools/ducats", "ducats",
            () -> v1HttpExchange.fetchDucats(warframeMarketApiProperties.getPlatform(),
                warframeMarketApiProperties.getLanguage(), warframeMarketApiProperties.getUserAgent(),
                authorization()));
    }

    /**
     * 获取市场统计结果。
     *
     * @param slug 市场物品的地址标识。
     * @return HTTP结果对象。
     */
    public HttpClient.HttpResult fetchMarketStatisticsResult(String slug) {
        return executeV1("/items/" + slug + "/statistics", "statistics " + slug,
            () -> requestStatistics(slug));
    }

    /** 单次后台行情请求，失败后由下一轮采样恢复。 */
    public HttpResult fetchMarketStatisticsOnce(String slug) {
        String url = buildUrl(warframeMarketApiProperties.getV1BaseUrl(), "/items/" + slug + "/statistics");
        return logFailures(httpClient.executeGetOnce(url, () -> requestStatistics(slug)), "v1", "statistics " + slug);
    }

    /** 使用当前平台及语言提交指定商品的统计请求。 */
    private ResponseEntity<String> requestStatistics(String slug) {
        return v1HttpExchange.fetchStatistics(slug, warframeMarketApiProperties.getPlatform(),
            warframeMarketApiProperties.getLanguage(), warframeMarketApiProperties.getUserAgent(), authorization());
    }

    /**
     * 拍卖搜索接口仍由 v1 提供，紫卡和玄骸/姐妹共用该协议。
     *
     * @param type 目标业务类型。
     * @param weaponUrlName 武器地址名称。
     * @param positiveStats 正面词条统计集合。
     * @param negativeStats 负面词条统计集合。
     * @return HTTP结果对象。
     */
    public HttpClient.HttpResult fetchAuctionSearchResult(String type, String weaponUrlName, List<String> positiveStats,
        List<String> negativeStats) {
        return searchAuctions(type, weaponUrlName, positiveStats, negativeStats, AuctionPriceSort.LOWEST_FIRST, null,
            false);
    }

    /**
     * @param weaponSlug 已确认的紫卡市场武器编码
     * @param window 按账号段位划出的互补采样范围
     * @return 价格降序的跨平台直售挂牌响应
     */
    public HttpResult fetchRivenListingWindow(String weaponSlug, RivenMasteryWindow window) {
        return searchAuctions(AuctionType.RIVEN.getCode(), weaponSlug, List.of(), List.of(),
            AuctionPriceSort.HIGHEST_FIRST, window, true);
    }

    /**
     * @param weaponSlug 已确认的紫卡市场武器编码
     * @return 价格升序的公开直售挂牌响应，一次尝试计入后台配额
     */
    public HttpResult fetchRivenLowPriceListings(String weaponSlug) {
        return searchAuctions(AuctionType.RIVEN.getCode(), weaponSlug, List.of(), List.of(),
            AuctionPriceSort.LOWEST_FIRST, null, true);
    }

    /**
     * 搜索{@code Auctions}。
     *
     * @param type 类型
     * @param weaponUrlName 武器URL名称
     * @param positiveStats 正面属性集合
     * @param negativeStats 负面属性集合
     * @param sort 排序
     * @param window 窗口
     * @param singleAttempt {@code single}尝试
     * @return HTTP结果
     */
    private HttpResult searchAuctions(String type, String weaponUrlName, List<String> positiveStats,
        List<String> negativeStats, AuctionPriceSort sort, RivenMasteryWindow window, boolean singleAttempt) {
        String positiveStatsValue = joinStats(positiveStats);
        String negativeStatsValue = joinStats(negativeStats);
        UriComponentsBuilder builder = UriComponentsBuilder.fromUri(warframeMarketApiProperties.getV1BaseUrl())
            .path("/auctions/search").queryParam("type", type).queryParam("weapon_url_name", weaponUrlName)
            .queryParam("polarity", "any").queryParam("buyout_policy", "direct").queryParam("sort_by", sort.getCode());
        if (positiveStatsValue != null) {
            builder.queryParam("positive_stats", positiveStatsValue);
        }
        if (negativeStatsValue != null) {
            builder.queryParam("negative_stats", negativeStatsValue);
        }
        Integer masteryMin = window == null ? null : window.getMinimum();
        Integer masteryMax = window == null ? null : window.getMaximum();
        if (window != null) {
            builder.queryParam("mastery_rank_min", masteryMin).queryParam("mastery_rank_max", masteryMax);
        }
        String url = builder.build().encode().toUriString();
        String crossplay = window == null ? null : "true";
        Supplier<ResponseEntity<String>> request = () -> v1HttpExchange.searchAuctions(type, weaponUrlName, "any",
            "direct", sort.getCode(), positiveStatsValue, negativeStatsValue, warframeMarketApiProperties.getPlatform(),
            crossplay, warframeMarketApiProperties.getLanguage(), warframeMarketApiProperties.getUserAgent(),
            authorization(), masteryMin, masteryMax);
        String description = "auction search " + weaponUrlName;
        return singleAttempt ? logFailures(httpClient.executeGetOnce(url, request), "v1", description)
            : execute(url, "v1", description, request);
    }

    /**
     * 读取并规范化当前配置的市场交易平台。
     *
     * @return 配置的市场平台对应的文本。
     */
    public String configuredMarketPlatform() {
        return warframeMarketApiProperties.getPlatform();
    }

    /**
     * 通过市场第二版协议执行请求。
     *
     * @param path 当前文件或业务资源的路径。
     * @param description 说明。
     * @param request 负责执行单次外部协议请求的回调。
     * @return HTTP结果对象。
     */
    private HttpClient.HttpResult executeV2(String path, String description, Supplier<ResponseEntity<String>> request) {
        return execute(buildUrl(warframeMarketApiProperties.getV2BaseUrl(), path), "v2", description, request);
    }

    /**
     * 通过市场第一版协议执行请求。
     *
     * @param path 当前文件或业务资源的路径。
     * @param description 说明。
     * @param request 负责执行单次外部协议请求的回调。
     * @return HTTP结果对象。
     */
    private HttpClient.HttpResult executeV1(String path, String description, Supplier<ResponseEntity<String>> request) {
        return execute(buildUrl(warframeMarketApiProperties.getV1BaseUrl(), path), "v1", description, request);
    }

    /**
     * 执行当前任务入口的业务操作。
     *
     * @param url 本次外部请求或资源的地址。
     * @param version 本次操作已经确定的数据版本。
     * @param description 说明。
     * @param request 负责执行单次外部协议请求的回调。
     * @return HTTP结果对象。
     */
    private HttpClient.HttpResult execute(String url, String version, String description,
        Supplier<ResponseEntity<String>> request) {
        return logFailures(httpClient.executeGet(url, request), version, description);
    }

    /**
     * 记录失败记录。
     *
     * @param httpResult HTTP结果
     * @param version 版本
     * @param description 说明
     * @return HTTP结果
     */
    private HttpResult logFailures(HttpResult httpResult, String version, String description) {
        if (httpResult != null && httpResult.isTooManyRequests()) {
            log.warn("Warframe.market rate limited ({}): {}", version, description);
        } else if (httpResult != null && !httpResult.isSuccess() && httpResult.statusCode() != 404) {
            log.warn("Failed to fetch Warframe Market {} via {}: {}", description, version, httpResult.statusCode());
        }
        return httpResult;
    }

    /**
     * 读取当前接口需要的授权请求头。
     *
     * @return 当前接口需要的授权请求头对应的文本。
     */
    private String authorization() {
        return CharSequenceUtil.isBlank(warframeMarketApiProperties.getApiKey()) ? null
            : "Bearer " + CharSequenceUtil.trim(warframeMarketApiProperties.getApiKey());
    }

    /**
     * 按市场接口协议拼接紫卡属性筛选参数。
     *
     * @param stats 词条统计集合。
     * @return 合并词条统计对应的文本。
     */
    private static String joinStats(List<String> stats) {
        return CollUtil.isEmpty(stats) ? null : String.join(",", stats);
    }

    /**
     * 将相对接口路径连接到配置的市场基础地址。
     *
     * @param baseUrl 基础地址。
     * @param path 当前文件或业务资源的路径。
     * @return 构造地址对应的文本。
     */
    private static String buildUrl(URI baseUrl, String path) {
        return UriComponentsBuilder.fromUri(baseUrl).path(path).build().encode().toUriString();
    }
}
