package com.nnm.bot.warframe.runtime.service.market.impl;

import com.nnm.bot.common.concurrent.SingleFlight;
import com.nnm.bot.core.metrics.BotMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.util.BooleanUtil;

import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.dto.market.OfficialMarketItemDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemResolutionDTO;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeItemResolverService;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.MarketErrorCode;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.AuctionType;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.RivenMasteryWindow;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.PresenceStatus;
import com.nnm.bot.warframe.runtime.constant.WarframeRankingCategory;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketOrderPageDTO;
import com.nnm.bot.common.http.HttpClient.HttpResult;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionEntryDTO.AttributeDTO;
import com.fasterxml.jackson.core.type.TypeReference;
import cn.hutool.core.collection.CollUtil;
import com.nnm.bot.common.error.BusinessException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JavaType;
import com.nnm.bot.warframe.runtime.rawdata.market.MarketResponseRawData;
import com.nnm.bot.warframe.runtime.rawdata.market.MarketResponseRawData.ItemRawData;
import com.nnm.bot.warframe.runtime.rawdata.market.MarketResponseRawData.OrderRawData;
import com.nnm.bot.warframe.runtime.rawdata.market.MarketResponseRawData.UserRawData;
import com.nnm.bot.warframe.runtime.rawdata.market.MarketResponseRawData.AuctionRawData;
import com.nnm.bot.warframe.runtime.rawdata.market.MarketResponseRawData.AuctionItemRawData;
import com.nnm.bot.warframe.runtime.rawdata.market.MarketResponseRawData.AttributeRawData;
import com.nnm.bot.warframe.runtime.rawdata.market.MarketResponseRawData.ItemSetRawData;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.common.response.PageResult;
import com.nnm.bot.warframe.constant.WarframeCacheNames;
import com.nnm.bot.warframe.runtime.cache.WarframeCacheReader;
import com.nnm.bot.warframe.runtime.client.market.WarframeMarketApiClient;
import com.nnm.bot.warframe.runtime.config.market.WarframeMarketApiProperties;
import com.nnm.bot.warframe.runtime.config.riven.WarframeRivenMarketProperties;
import com.nnm.bot.warframe.runtime.mapper.market.WarframeMarketItemMapper;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketAuctionQuery;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionPageDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionSnapshotDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionEntryDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionWeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemSetDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemSummaryDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketOrderDTO;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketOrderQuery;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketOrderSnapshotDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketOrderEntryDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketStatisticsDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenPriceSampleDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketListingDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.MarketStatisticDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketUserDTO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.function.Supplier;
import com.nnm.bot.warframe.runtime.rawdata.market.MarketResponseRawData.PayloadRawData;
import com.nnm.bot.warframe.runtime.rawdata.market.MarketResponseRawData.StatisticRawData;
import java.util.List;
import java.time.Instant;
import java.time.Clock;
import java.time.format.DateTimeParseException;

import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MAX_POSITIVE_STATS;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MIN_POSITIVE_STATS;

/**
 * Warframe Market 统一业务服务：接收查询对象，完成缓存、响应解析、筛选和分页。 HTTP 地址及请求头仅由 ApiClient 管理，命令语法和摘要仅由 Plugin 处理。
 */
@Slf4j
@Service
public class WarframeMarketServiceImpl implements WarframeMarketService {
    /** 可选的本机运行指标。 */
    @Autowired(required = false)
    private MeterRegistry metrics;
    private final SingleFlight<OrderKey, Optional<WarframeMarketOrderSnapshotDTO>> orders = new SingleFlight<>();
    private final SingleFlight<AuctionKey, Optional<WarframeMarketAuctionSnapshotDTO>> auctions = new SingleFlight<>();

    /** 挂单不能跨平台共享。 */
    private record OrderKey(String slug, String platform) {}

    /** 所有上游筛选条件共同决定拍卖请求。 */
    private record AuctionKey(String type, String weapon, List<String> positive, List<String> negative) {}

    /** 拍卖命令每页最多展示五单，避免 QQ 消息和图片过长。 */
    private static final int AUCTION_PAGE_SIZE = 5;
    private static final int RIVEN_AUCTION_PAGE_SIZE = 6;
    /** Warframe Market v1 搜索一次暴露的挂牌数量。 */
    private static final int RIVEN_LISTING_WINDOW_LIMIT = 100;

    @Resource
    private WarframeMarketApiClient apiClient;
    @Resource
    private ObjectMapper objectMapper;
    @Resource
    private WarframeMarketItemMapper itemParser;
    /** 为正常订单查询提供已采纳的商品详情，避免一次额外的同步 Market 请求。 */
    @Resource
    private WarframeOfficialLookupService officialLookup;
    /** 使用市场目录提供的游戏物品完整路径定位已采纳的说明。 */
    @Resource
    private WarframeItemResolverService itemResolver;
    @Resource
    private WarframeCacheReader cacheReader;
    @Resource
    private CacheManager cacheManager;
    @Resource
    private WarframeMarketApiProperties warframeMarketApiProperties;
    /** 最近挂牌的时间窗口，与价格走势的采样条件独立。 */
    @Resource
    private WarframeRivenMarketProperties rivenMarketProperties;
    /** 使用同一时点校验挂牌创建时间与采样窗口。 */
    @Resource(name = "warframeClock")
    private Clock clock;

    /**
     * 订单 API 返回全量挂单，分页必须在可见性、在线状态及等级筛选之后执行。
     *
     * @param query 当前业务的查询条件。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    @Override
    public Optional<WarframeMarketOrderPageDTO> queryOrders(WarframeMarketOrderQuery query) {
        Objects.requireNonNull(query, "query");
        return fetchOrders(query.marketSlug(), query.platform()).map(snapshot -> {
            Optional<WarframeMarketItemDTO> adoptedItem = orderDetails(query.marketSlug());
            WarframeMarketItemDTO warframeMarketItem = adoptedItem.orElse(snapshot.item());
            List<WarframeMarketItemSummaryDTO> setItems = List.of();
            if (query.includeSetDetails() && (BooleanUtil.isTrue(warframeMarketItem.setRoot())
                || CollUtil.isNotEmpty(warframeMarketItem.setParts()))) {
                try {
                    setItems = fetchItemSet(query.marketSlug())
                        .map(set -> set.items().stream().map(item -> WarframeMarketItemSummaryDTO.from(item, null)).toList())
                        .orElseGet(List::of);
                } catch (RuntimeException exception) {
                    // 部件详情是增强数据；上游故障时仍返回已获得的有效订单。
                    log.warn("Unable to load market set for [{}]", query.marketSlug(), exception);
                }
            }
            Integer maxRank = warframeMarketItem.maxRank() == null ? snapshot.maxRank() : warframeMarketItem.maxRank();
            List<WarframeMarketOrderDTO> orders = snapshot.orders().stream()
                .filter(order -> query.filter().accepts(order.orderType())).filter(WarframeMarketOrderDTO::visible)
                .filter(order -> PresenceStatus.fromCode(order.status()).isVisible())
                .filter(order -> matchesMaxRank(query.maxLevel(), maxRank, warframeMarketItem, order))
                .sorted(Comparator.comparing((WarframeMarketOrderDTO order) -> !"sell".equals(order.orderType()))
                    .thenComparingLong(
                        order -> "sell".equals(order.orderType()) ? order.platinum() : -(long)order.platinum())
                    .thenComparing(WarframeMarketOrderDTO::userName))
                .toList();
            PageResult<WarframeMarketOrderDTO> selected =
                page(orders, query.page(), warframeMarketApiProperties.getOrderPageSize());
            PageResult<WarframeMarketOrderEntryDTO> page =
                PageResult.of(selected.records().stream().map(WarframeMarketOrderEntryDTO::from).toList(),
                    selected.current(), selected.size(), selected.total());
            String name = warframeMarketItem.localizedName("zh-hans");
            if (CharSequenceUtil.isBlank(name))
                name = snapshot.itemName();
            if (CharSequenceUtil.isBlank(name))
                name = query.itemInput();
            String description = adoptedItem.map(WarframeMarketItemMapper::localizedDescription).orElse(null);
            return new WarframeMarketOrderPageDTO(name, query.itemInput(), query.marketSlug(), snapshot.platform(),
                query.filter(), query.maxLevel(), maxRank, page, price(orders, "sell"), price(orders, "buy"),
                WarframeMarketItemSummaryDTO.from(warframeMarketItem, description), setItems);
        });
    }

    /** 目录读取失败时，已取得的挂单仍可使用快照中的交易字段。 */
    private Optional<WarframeMarketItemDTO> orderDetails(String slug) {
        try {
            return itemDetails(slug);
        } catch (RuntimeException failure) {
            log.warn("市场订单商品详情不可用，保留已有订单 商品={}", slug, failure);
            return Optional.empty();
        }
    }

    /** {@inheritDoc} 说明缺失时保留已采纳的名称、图标和规格。 */
    @Override
    public Optional<WarframeMarketItemDTO> itemDetails(String slug) {
        if (blank(slug))
            return Optional.empty();
        String key = norm(slug);
        WarframeOfficialRecordReadDTO record =
            officialLookup.records(WarframeOfficialDataDomain.MARKET_ITEM, List.of(key)).get(key);
        if (record == null || !(record.data() instanceof OfficialMarketItemDTO item))
            return Optional.empty();
        String description = null;
        try {
            description = adoptedItemDescription(item);
        } catch (RuntimeException failure) {
            // 游戏说明是商品资料中的可选字段，不能影响已确认的商品身份。
            log.warn("已采纳商品的游戏说明不可用 商品={}", key, failure);
        }
        return Optional.of(itemParser.fromOfficial(item, description));
    }

    /** 用已采纳市场映射的完整游戏路径找简介和效果，不按可能重名的显示名称猜测物品身份。 */
    private String adoptedItemDescription(OfficialMarketItemDTO item) {
        String gameRef = CharSequenceUtil.firstNonBlank(item.getGameItemUniqueName(), item.getGameRef());
        if (CharSequenceUtil.isBlank(gameRef) || !gameRef.startsWith("/Lotus/"))
            return null;
        String key = norm(gameRef);
        WarframeOfficialDataDomain taggedDomain = switch (WarframeRankingCategory.classify(
            Set.copyOf(CollUtil.emptyIfNull(item.getTags())))) {
            case ARCANE -> WarframeOfficialDataDomain.ARCANE;
            case MOD -> WarframeOfficialDataDomain.UPGRADE;
            default -> null;
        };
        WarframeOfficialRecordReadDTO gameItem = taggedDomain == null ? null
            : officialLookup.records(taggedDomain, List.of(key)).get(key);
        if (gameItem == null)
            gameItem = exactGameRecord(gameRef);
        String description = WarframeMarketItemMapper.gameDescription(gameItem);
        if (CharSequenceUtil.isNotBlank(description))
            return description;
        WarframeOfficialRecordReadDTO localization =
            officialLookup.records(WarframeOfficialDataDomain.ITEM_LOCALIZATION, List.of(key)).get(key);
        return WarframeMarketItemMapper.gameDescription(localization);
    }

    /** 精确路径须在已有物品索引中唯一命中，才读取身份所属的数据集。 */
    private WarframeOfficialRecordReadDTO exactGameRecord(String gameRef) {
        WarframeItemResolutionDTO identifiedItem = itemResolver.resolveExact(gameRef);
        if (identifiedItem == null || !identifiedItem.found())
            return null;
        WarframeItemDTO itemIdentity = identifiedItem.item();
        WarframeOfficialDataDomain domain = WarframeOfficialDataDomain.fromCode(itemIdentity.getDomainCode());
        if (domain == WarframeOfficialDataDomain.OTHER || itemIdentity.getId() == null)
            return null;
        return officialLookup.recordsByIds(domain, List.of(itemIdentity.getId())).get(itemIdentity.getId());
    }

    /**
     * 正负词条交给上游过滤，本地只处理展示排序与分页。
     *
     * @param query 当前业务的查询条件。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    @Override
    public Optional<WarframeMarketAuctionPageDTO> queryAuctions(WarframeMarketAuctionQuery query) {
        Objects.requireNonNull(query, "query");
        List<String> negative =
            query.requireNegative() && CollUtil.isEmpty(query.negativeStats()) ? List.of("has") : query.negativeStats();
        return searchAuctions(query.type(), query.weaponSlug(), query.positiveStats(), negative).map(snapshot -> {
            List<WarframeMarketAuctionEntryDTO> auctions = snapshot.auctions().stream()
                // “负任意”不等于忽略条件，须在分页前筛出确实带负词条的紫卡。
                .filter(auction -> !query.requireNegative()
                    || auction.item().attributes().stream().anyMatch(attribute -> !attribute.positive()))
                .sorted(Comparator
                    .comparing(WarframeMarketServiceImpl::auctionPrice, Comparator.nullsLast(Integer::compareTo))
                    .thenComparing(WarframeMarketAuctionEntryDTO::id))
                .toList();
            int pageSize = AuctionType.RIVEN.getCode().equals(query.type()) ? RIVEN_AUCTION_PAGE_SIZE : AUCTION_PAGE_SIZE;
            return new WarframeMarketAuctionPageDTO(query.type(), query.weaponName(), query.weaponSlug(),
                query.positiveStats(), query.negativeStats(), page(auctions, query.page(), pageSize), query.requireNegative());
        });
    }

    /**
     * 取得指定物品和平台的市场订单快照。
     *
     * @param slug 市场物品的地址标识。
     * @param platform 市场或官方接口使用的平台代码。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    @Override
    public Optional<WarframeMarketOrderSnapshotDTO> fetchOrders(String slug, String platform) {
        if (blank(slug))
            return Optional.empty();
        String normalizedSlug = norm(slug);
        String normalizedPlatform = blank(platform) ? norm(apiClient.configuredMarketPlatform()) : norm(platform);
        return orders.load(new OrderKey(normalizedSlug, normalizedPlatform), () -> {
            BotMetrics.event(metrics, "order.fetch");
            return loadOrders(normalizedSlug, normalizedPlatform);
        }, () -> BotMetrics.event(metrics, "order.join"));
    }

    /**
     * 从市场接口读取订单并转换为非受管订单快照。
     *
     * @param slug 市场物品的地址标识。
     * @param platform 市场或官方接口使用的平台代码。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    private Optional<WarframeMarketOrderSnapshotDTO> loadOrders(String slug, String platform) {
        HttpResult httpResult = apiClient.fetchMarketOrdersResult(slug, platform);
        if (httpResult != null && httpResult.statusCode() == HttpStatus.NOT_FOUND.value())
            throw new BusinessException(MarketErrorCode.ITEM_NOT_FOUND);
        if (!success(httpResult))
            return Optional.empty();
        MarketResponseRawData<List<OrderRawData>> root = readResponse(httpResult,
            objectMapper.getTypeFactory().constructCollectionType(List.class, OrderRawData.class), slug);
        PayloadRawData payloadRawData = root.getPayload();
        ItemRawData itemRawData = payloadRawData == null ? root.getItem() : payloadRawData.getItem();
        List<OrderRawData> values = payloadRawData == null ? root.getData() : payloadRawData.getOrders();
        if (values == null)
            values = root.getData();
        if (values == null)
            throw new WarframeMarketDataException("市场响应缺少订单数组：" + slug, null);
        List<WarframeMarketOrderDTO> orders = values.stream().map(this::parseOrder).toList();
        WarframeMarketItemDTO details = itemParser.parse(itemRawData);
        String name = details.localizedName("zh-hans");
        if (CharSequenceUtil.isBlank(name))
            name = details.localizedName("en");
        return Optional.of(new WarframeMarketOrderSnapshotDTO(name, details.maxRank(),
            blank(platform) ? apiClient.configuredMarketPlatform() : platform, orders, httpResult.body(), details,
            root.getApiVersion(), error(root.getError())));
    }

    /**
     * 取得市场套装及其部件详情。
     *
     * @param slug 市场物品的地址标识。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    @Override
    public Optional<WarframeMarketItemSetDTO> fetchItemSet(String slug) {
        if (blank(slug))
            return Optional.empty();
        return cached(WarframeCacheNames.METADATA, List.of("market:set", norm(slug)), () -> loadItemSet(norm(slug)));
    }

    /**
     * 从市场接口读取套装及其部件列表。
     *
     * @param slug 市场物品的地址标识。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    private Optional<WarframeMarketItemSetDTO> loadItemSet(String slug) {
        HttpResult response = apiClient.fetchMarketItemSetResult(CharSequenceUtil.trim(slug));
        if (!success(response))
            return Optional.empty();
        MarketResponseRawData<ItemSetRawData> root =
            readResponse(response, objectMapper.constructType(ItemSetRawData.class), slug);
        ItemSetRawData itemSetRawData = root.getData();
        if (itemSetRawData == null || itemSetRawData.getItems() == null)
            return Optional.empty();
        return Optional.of(new WarframeMarketItemSetDTO(itemSetRawData.getId(),
            itemSetRawData.getItems().stream().map(itemParser::parse).toList(), root.getApiVersion(),
            error(root.getError()), response.body()));
    }

    /**
     * 读取市场物品目录。
     *
     * @return 市场物品的非受管详情组成的列表。
     */
    @Override
    public List<WarframeMarketItemDTO> fetchItems() {
        return cached(WarframeCacheNames.METADATA, "market:items", () -> {
            List<WarframeMarketItemDTO> items = loadItems();
            return CollUtil.isEmpty(items) ? Optional.empty() : Optional.of(items);
        }).orElseGet(List::of);
    }

    /**
     * 从市场接口读取物品目录列表。
     *
     * @return 市场物品的非受管详情组成的列表。
     */
    private List<WarframeMarketItemDTO> loadItems() {
        HttpResult response = apiClient.fetchMarketItemsResult();
        return parseCatalog(response);
    }

    /**
     * 读取指定拍卖类别可选的武器目录。
     *
     * @param type 目标业务类型。
     * @return 市场物品的非受管详情组成的列表。
     */
    @Override
    public List<WarframeMarketAuctionWeaponDTO> fetchAuctionWeapons(String type) {
        String normalized = norm(type);
        if (!AuctionType.supports(normalized)) {
            throw new BusinessException(MarketErrorCode.UNSUPPORTED_AUCTION_TYPE);
        }
        return cached(WarframeCacheNames.METADATA, List.of("market:auction-weapons", normalized), () -> {
            List<WarframeMarketAuctionWeaponDTO> items = parseCatalog(apiClient.fetchAuctionWeaponsResult(normalized))
                .stream().map(item -> new WarframeMarketAuctionWeaponDTO(item.slug(), item.gameRef(),
                    item.localizedName("en"), item.localizedName("zh-hans")))
                .toList();
            return CollUtil.isEmpty(items) ? Optional.empty() : Optional.of(items);
        }).orElseGet(List::of);
    }

    /**
     * 目录与拍卖武器均使用 v2 的 slug/i18n 结构，但缓存按用途和类型隔离。
     *
     * @param response 上游接口返回的响应。
     * @return 市场物品的非受管详情组成的列表。
     */
    private List<WarframeMarketItemDTO> parseCatalog(HttpResult response) {
        if (!success(response))
            return List.of();
        MarketResponseRawData<List<ItemRawData>> root = readResponse(response,
            objectMapper.getTypeFactory().constructCollectionType(List.class, ItemRawData.class), "物品目录");
        List<ItemRawData> values = root.getData();
        if (values == null && root.getPayload() != null)
            values = root.getPayload().getItems();
        return CollUtil.isEmpty(values) ? List.of() : values.stream().map(itemParser::parse).toList();
    }

    /**
     * 查询指定物品及词条条件的市场拍卖。
     *
     * @param type 目标业务类型。
     * @param weapon 武器。
     * @param positive 正面集合。
     * @param negative 负面集合。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    @Override
    public Optional<WarframeMarketAuctionSnapshotDTO> searchAuctions(String type, String weapon, List<String> positive,
        List<String> negative) {
        if (blank(weapon))
            return Optional.empty();
        String t = norm(type), w = norm(weapon);
        List<String> p = normalize(positive), n = normalize(negative);
        return auctions.load(new AuctionKey(t, w, p, n), () -> {
            BotMetrics.event(metrics, "auction.fetch");
            return loadAuctions(t, w, p, n);
        }, () -> BotMetrics.event(metrics, "auction.join"));
    }

    /**
     * 从市场接口读取拍卖并排除离线发布者。
     *
     * @param t 拍卖类别代码。
     * @param w 武器的市场标识。
     * @param p 正面词条筛选列表。
     * @param n 负面词条筛选列表。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    private Optional<WarframeMarketAuctionSnapshotDTO> loadAuctions(String t, String w, List<String> p,
        List<String> n) {
        HttpResult response = apiClient.fetchAuctionSearchResult(t, w, p, n);
        if (!success(response))
            return Optional.empty();
        MarketResponseRawData<Void> root = readResponse(response, objectMapper.constructType(Void.class), w);
        if (root.getPayload() == null || root.getPayload().getAuctions() == null) {
            throw new WarframeMarketDataException("市场响应缺少拍卖数组：" + w, null);
        }
        List<WarframeMarketAuctionEntryDTO> auctions = root.getPayload().getAuctions().stream()
            .filter(
                value -> value.getOwner() == null || PresenceStatus.fromCode(value.getOwner().getStatus()).isVisible())
            .map(this::parseAuction).toList();
        return Optional.of(new WarframeMarketAuctionSnapshotDTO(t, w, auctions, p, n));
    }

    /**
     * 检查公开竞拍是否满足条件。
     *
     * @param auction 竞拍
     * @return 检查通过时返回 true
     */
    private static boolean publicAuction(AuctionRawData auction) {
        return auction != null && BooleanUtil.isTrue(auction.getVisible()) && BooleanUtil.isFalse(auction.getClosed())
            && BooleanUtil.isFalse(auction.getPrivateListing()) && !blank(auction.getId())
            && auction.getOwner() != null;
    }

    /**
     * 返回紫卡挂单窗口。
     *
     * @param weaponSlug 武器路由短名
     * @param window 窗口
     * @return 匹配到的结果，找不到时为空
     */
    @Override
    public Optional<List<WarframeRivenMarketListingDTO>> rivenListingWindow(String weaponSlug,
        RivenMasteryWindow window) {
        if (blank(weaponSlug))
            return Optional.empty();
        String slug = norm(weaponSlug);
        HttpResult response = apiClient.fetchRivenListingWindow(slug, window);
        if (!success(response))
            return Optional.empty();
        MarketResponseRawData<Void> root;
        try {
            root = readResponse(response, objectMapper.constructType(Void.class), slug);
        } catch (WarframeMarketDataException invalid) {
            log.debug("紫卡挂牌窗口暂不可解析 武器={} 窗口={}", slug, window, invalid);
            return Optional.empty();
        }
        if (root == null || root.getPayload() == null || root.getPayload().getAuctions() == null)
            return Optional.empty();
        Instant now = clock.instant();
        Instant cutoff = now.minus(rivenMarketProperties.getListingAge());
        Map<String, WarframeRivenMarketListingDTO> listings = new LinkedHashMap<>();
        for (AuctionRawData raw : root.getPayload().getAuctions()) {
            if (!publicDirectAuction(raw))
                continue;
            Instant created = listingCreatedAt(raw.getCreated(), cutoff, now);
            if (created == null)
                continue;
            AuctionItemRawData auctionItemRawData = raw.getItem();
            if (auctionItemRawData == null || !AuctionType.RIVEN.getCode().equals(auctionItemRawData.getType())
                || !slug.equals(auctionItemRawData.getWeaponUrlName())
                || !window.contains(auctionItemRawData.getMasteryLevel())
                || CollUtil.isEmpty(auctionItemRawData.getAttributes()))
                continue;
            Set<String> positive = new HashSet<>();
            Set<String> negative = new HashSet<>();
            for (AttributeRawData attribute : auctionItemRawData.getAttributes()) {
                if (attribute != null && attribute.getPositive() != null && !blank(attribute.getUrlName()))
                    (BooleanUtil.isTrue(attribute.getPositive()) ? positive : negative).add(attribute.getUrlName());
            }
            if (positive.size() < MIN_POSITIVE_STATS || positive.size() > MAX_POSITIVE_STATS || negative.size() != 1
                || positive.size() + negative.size() != auctionItemRawData.getAttributes().size()
                || positive.stream().anyMatch(negative::contains))
                continue;
            listings.putIfAbsent(raw.getId(), new WarframeRivenMarketListingDTO(raw.getId(), raw.getBuyoutPrice(),
                Set.copyOf(positive), Set.copyOf(negative), created));
        }
        return Optional.of(
            listings.values().stream().sorted(Comparator.comparingInt(WarframeRivenMarketListingDTO::price).reversed())
                .limit(RIVEN_LISTING_WINDOW_LIMIT).toList());
    }

    /**
     * 返回挂单创建时间。
     *
     * @param created 创建时刻
     * @param cutoff 本次操作使用的截止点
     * @param observedAt 本次操作使用的{@code observed}时间
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    private static Instant listingCreatedAt(String created, Instant cutoff, Instant observedAt) {
        if (blank(created))
            return null;
        try {
            Instant value = Instant.parse(created);
            return value.isBefore(cutoff) || value.isAfter(observedAt) ? null : value;
        } catch (DateTimeParseException invalid) {
            return null;
        }
    }

    /**
     * 检查公开直售拍卖是否满足条件。
     *
     * @param auction 竞拍
     * @return 检查通过时返回 true
     */
    private static boolean publicDirectAuction(AuctionRawData auction) {
        return publicAuction(auction) && BooleanUtil.isTrue(auction.getDirectSell()) && auction.getBuyoutPrice() != null
            && auction.getBuyoutPrice() > 0;
    }

    /**
     * 提供该实现适用的机器人渠道平台。
     *
     * @return 该实现适用的机器人渠道平台
     */
    @Override
    public String platform() {
        return apiClient.configuredMarketPlatform();
    }

    /**
     * 返回紫卡价格样本。
     *
     * @param weaponSlug 武器路由短名
     * @return 匹配到的结果，找不到时为空
     */
    @Override
    public Optional<WarframeRivenPriceSampleDTO> rivenPriceSample(String weaponSlug) {
        String slug = norm(weaponSlug);
        HttpResult response = apiClient.fetchRivenLowPriceListings(slug);
        if (!success(response))
            return Optional.empty();
        MarketResponseRawData<Void> root = readResponse(response, objectMapper.constructType(Void.class), slug);
        if (root.getPayload() == null || root.getPayload().getAuctions() == null)
            return Optional.empty();
        Instant observedAt = clock.instant();
        Instant cutoff = observedAt.minus(rivenMarketProperties.getLowPriceListingAge());
        Map<String, Integer> prices = new LinkedHashMap<>();
        for (AuctionRawData auction : root.getPayload().getAuctions()) {
            if (!publicDirectAuction(auction) || listingCreatedAt(auction.getCreated(), cutoff, observedAt) == null)
                continue;
            AuctionItemRawData item = auction.getItem();
            if (item != null && AuctionType.RIVEN.getCode().equals(item.getType())
                && slug.equals(item.getWeaponUrlName()))
                prices.putIfAbsent(auction.getId(), auction.getBuyoutPrice());
        }
        return Optional.of(new WarframeRivenPriceSampleDTO(observedAt, List.copyOf(prices.values())));
    }

    /**
     * 取得市场物品的成交统计。
     *
     * @param slug 市场物品的地址标识。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    @Override
    public Optional<WarframeMarketStatisticsDTO> fetchStatistics(String slug) {
        if (blank(slug))
            return Optional.empty();
        String marketSlug = norm(slug);
        return cached(WarframeCacheNames.MARKET_STATISTICS, List.of("statistics", marketSlug), () -> {
            HttpResult response = apiClient.fetchMarketStatisticsResult(marketSlug);
            if (response != null && response.statusCode() == HttpStatus.NOT_FOUND.value())
                throw new BusinessException(MarketErrorCode.ITEM_NOT_FOUND);
            return loadStatistics(marketSlug, response, false);
        });
    }

    /** {@inheritDoc} 后台只持久化计算结果，避免整批统计挤占实时市场缓存。 */
    @Override
    public Optional<WarframeMarketStatisticsDTO> fetchRankingStatistics(String slug) {
        HttpResult response = apiClient.fetchMarketStatisticsResult(slug);
        if (response != null && response.isTooManyRequests())
            throw new BusinessException(MarketErrorCode.STATISTICS_RATE_LIMITED);
        try {
            return loadStatistics(slug, response, true);
        } catch (WarframeMarketDataException invalidResponse) {
            log.warn("市场成交统计暂不可采纳 商品={}", slug, invalidResponse);
            return Optional.empty();
        }
    }

    /**
     * 从市场接口读取物品的成交统计。
     *
     * @param slug 市场物品的地址标识。
     * @param response 已取得的统计响应。
     * @param rankingWindow 排行采样需要完整的小时及日统计数组。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    private Optional<WarframeMarketStatisticsDTO> loadStatistics(String slug, HttpResult response, boolean rankingWindow) {
        if (!success(response))
            return Optional.empty();
        MarketResponseRawData<Void> root = readResponse(response, objectMapper.constructType(Void.class), slug);
        PayloadRawData payload = root.getPayload();
        if (payload == null || payload.getStatisticsClosed() == null
            || (rankingWindow && (payload.getStatisticsClosed().getDays90() == null
                || payload.getStatisticsClosed().getHours48() == null)))
            return Optional.empty();
        return Optional.of(new WarframeMarketStatisticsDTO(slug, apiClient.configuredMarketPlatform(),
            statisticsRows(payload.getStatisticsClosed().getHours48()),
            statisticsRows(payload.getStatisticsClosed().getDays90())));
    }

    /**
     * 返回符合当前条件的统计数据行集合。
     *
     * @param values 值集合
     * @return 匹配到的市场{@code Statistic}DTO列表
     */
    private static List<MarketStatisticDTO> statisticsRows(List<StatisticRawData> values) {
        return CollUtil.emptyIfNull(values).stream().filter(Objects::nonNull)
            .map(value -> new MarketStatisticDTO(value.getDatetime(), value.getVolume(), value.getOrderType(),
                value.getMinimum(), value.getMaximum(), value.getAverage(), value.getWeightedAverage(),
                value.getMedian(), value.getModRank(), value.getSubtype()))
            .toList();
    }

    /**
     * 清除当前业务使用的缓存区域。
     */
    @Override
    public void clearCache() {
        for (String name : List.of(WarframeCacheNames.METADATA, WarframeCacheNames.MARKET_STATISTICS)) {
            Cache cache = cacheManager.getCache(name);
            if (cache != null)
                cache.clear();
        }
    }

    /**
     * 显式缓存避免合并服务后内部调用绕过 Spring AOP，也不再依赖 SpEL 参数名。 使用缓存自身的同键加载协调；请求失败不缓存，真实的空订单快照仍可缓存。
     *
     * @param cacheName 缓存名称。
     * @param key 当前记录或字段的查找键。
     * @param loader 加载器。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    private <T> Optional<T> cached(String cacheName, Object key, Supplier<Optional<T>> loader) {
        return cacheReader.get(cacheName, key, loader);
    }

    /**
     * 对已筛选数据执行分页。
     *
     * @param values 待处理的值集合。
     * @param page 从一开始的页码。
     * @param size 当前操作允许的数据数量。
     * @return 包含当前页记录及总数的分页结果。
     */
    private static <T> PageResult<T> page(List<T> values, int page, int size) {
        // 先以 long 运算，避免用户输入超大页码导致负数下标。
        int from = (int)Math.min(((long)page - 1) * size, values.size());
        return PageResult.of(values.subList(from, Math.min(from + size, values.size())), page, size, values.size());
    }

    /**
     * 按订单方向计算当前页面使用的价格摘要。
     *
     * @param orders 订单集合。
     * @param type 目标业务类型。
     * @return 按订单方向计算当前页面使用的价格摘要对应的文本。
     */
    private static String price(List<WarframeMarketOrderDTO> orders, String type) {
        return orders.stream().filter(order -> type.equals(order.orderType())).findFirst()
            .map(order -> order.platinum() + " 白金").orElse("");
    }

    /**
     * 判断订单等级是否满足当前最高等级筛选。
     *
     * @param requested 请求的。
     * @param maxRank 最大等级。
     * @param item 当前物品或集合成员。
     * @param order 成员在输入集合中的位置。
     * @return 满足订单等级是否满足当前最高等级筛选时为真，否则为假。
     */
    private static boolean matchesMaxRank(boolean requested, Integer maxRank, WarframeMarketItemDTO item,
        WarframeMarketOrderDTO order) {
        if (!requested)
            return true;
        Integer maxAmberStars = item.maxAmberStars();
        Integer maxCyanStars = item.maxCyanStars();
        // 目录无强化上限时仍接受无等级或星槽规格的挂单。带强化规格的挂单无法据此确认为满级。
        if (maxRank == null && maxAmberStars == null && maxCyanStars == null)
            return order.rank() == null && order.amberStars() == null && order.cyanStars() == null;
        return (maxRank == null || maxRank.equals(order.rank()))
            && (maxAmberStars == null || maxAmberStars.equals(order.amberStars()))
            && (maxCyanStars == null || maxCyanStars.equals(order.cyanStars()));
    }

    /**
     * 将拍卖的固定字段映射到业务 DTO。
     *
     * @param auctionRawData 已绑定的原始拍卖
     * @return 包含价格、发布者与物品词条的拍卖 DTO
     */
    private WarframeMarketAuctionEntryDTO parseAuction(AuctionRawData auctionRawData) {
        Objects.requireNonNull(auctionRawData, "拍卖记录不能为空");
        UserRawData owner = auctionRawData.getOwner() == null ? new UserRawData() : auctionRawData.getOwner();
        AuctionItemRawData item =
            auctionRawData.getItem() == null ? new AuctionItemRawData() : auctionRawData.getItem();
        List<AttributeDTO> attributes = CollUtil.isEmpty(item.getAttributes()) ? List.of()
            : item.getAttributes().stream()
                .map(attribute -> new AttributeDTO(attribute.getUrlName(),
                    attribute.getValue() == null ? null : attribute.getValue().doubleValue(),
                    BooleanUtil.isTrue(attribute.getPositive())))
                .toList();
        String status = CharSequenceUtil.emptyIfNull(owner.getStatus());
        String statusText = PresenceStatus.fromCode(status).displayText(status);
        return new WarframeMarketAuctionEntryDTO(auctionRawData.getId(), owner.getIngameName(), status, statusText,
            owner.getReputation(), auctionRawData.getStartingPrice(), auctionRawData.getBuyoutPrice(), auctionRawData.getTopBid(),
            BooleanUtil.isTrue(auctionRawData.getDirectSell()), auctionRawData.getCreated(),
            new WarframeMarketAuctionEntryDTO.AuctionItemDTO(item.getType(), item.getWeaponUrlName(), item.getName(),
                item.getModRank(), item.getRerolls(), item.getMasteryLevel(), item.getPolarity(), item.getElement(),
                item.getDamage(), item.getEphemera(), item.getQuirk(), attributes));
    }

    /**
     * 优先选择一口价，缺省时使用起拍价。
     *
     * @param auction 拍卖。
     * @return 当前操作计算或读取的数值。
     */
    private static Integer auctionPrice(WarframeMarketAuctionEntryDTO auction) {
        return auction.buyoutPrice() == null ? auction.startingPrice() : auction.buyoutPrice();
    }

    /**
     * 将订单及其发布者映射为非受管 DTO。
     *
     * @param order 已按市场协议绑定的订单
     * @return 规范化的订单，缺省可见性按公开处理
     */
    private WarframeMarketOrderDTO parseOrder(OrderRawData order) {
        Objects.requireNonNull(order, "订单不能为空");
        UserRawData user = order.getUser() == null ? new UserRawData() : order.getUser();
        return new WarframeMarketOrderDTO(order.getId(),
            CharSequenceUtil.emptyIfNull(order.getType()).toLowerCase(Locale.ROOT),
            order.getPlatinum() == null ? 0 : order.getPlatinum(),
            order.getQuantity() == null ? 0 : order.getQuantity(), order.getPerTrade(), order.getSubtype(),
            order.getRank(), order.getCharges(), order.getAmberStars(), order.getCyanStars(),
            !BooleanUtil.isFalse(order.getVisible()), order.getCreatedAt(), order.getUpdatedAt(), order.getItemId(),
            order.getGroupId(),
            new WarframeMarketUserDTO(user.getId(), user.getIngameName(), user.getSlug(), user.getReputation(),
                user.getPlatform(), BooleanUtil.isTrue(user.getCrossplay()), user.getLocale(), user.getStatus(),
                user.getAvatar(), user.getLastSeen(), user.getActivity(),
                objectMapper.convertValue(user, new TypeReference<>() {})),
            objectMapper.convertValue(order, new TypeReference<>() {}));
    }

    /**
     * 在外部协议边界执行一次具体类型绑定，业务方法不重复捕获同一解析异常。
     *
     * @param response 成功的市场 HTTP 响应
     * @param dataType 该端点数据区的具体类型
     * @return 已绑定的协议响应
     * @param identity 用于定位本次请求的业务身份。
     */
    private <T> MarketResponseRawData<T> readResponse(HttpResult response, JavaType dataType, String identity) {
        try {
            return objectMapper.readValue(response.body(),
                objectMapper.getTypeFactory().constructParametricType(MarketResponseRawData.class, dataType));
        } catch (JsonProcessingException exception) {
            throw new WarframeMarketDataException("市场响应不符合类型化字段合同：" + identity + "：" + exception.getOriginalMessage(),
                exception);
        }
    }

    /**
     * 规范化输入，消除查询或比较时的格式差异。
     *
     * @param values 待处理的值集合。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    private static List<String> normalize(List<String> values) {
        return values == null ? List.of()
            : values.stream().filter(v -> !blank(v)).map(WarframeMarketServiceImpl::norm).distinct().sorted().toList();
    }

    /**
     * 规范化文本的首尾空白和大小写，供查找键比较使用。
     *
     * @param value 待校验或规范化的文本。
     * @return 规范化文本的首尾空白和大小写，供查找键比较使用对应的文本。
     */
    private static String norm(String value) {
        return value == null ? "" : CharSequenceUtil.trim(value).toLowerCase(Locale.ROOT);
    }

    /**
     * 判断 HTTP 响应是否成功且包含可用正文。
     *
     * @param r 当前 HTTP 响应。
     * @return 满足 HTTP 响应是否成功且包含可用正文时为真，否则为假。
     */
    private static boolean success(HttpResult r) {
        return r != null && r.isSuccess() && !blank(r.body());
    }

    /**
     * 判断文本是否缺失或仅包含空白字符。
     *
     * @param value 待校验或规范化的文本。
     * @return 满足文本是否缺失或仅包含空白字符时为真，否则为假。
     */
    private static boolean blank(String value) {
        return CharSequenceUtil.isBlank(value);
    }

    /**
     * 保留上游错误的 JSON 表达，仅用于排障输出。
     *
     * @param value 上游错误原文，可为空
     * @return 错误的 JSON 文本；未提供错误时返回空字符串
     */
    private String error(Object value) {
        if (value == null)
            return "";
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new WarframeMarketDataException("市场错误原文无法序列化", exception);
        }
    }

}
