package com.nnm.bot.warframe.runtime.service.market.impl;

import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MAX_POSITIVE_STATS;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MIN_POSITIVE_STATS;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.HashUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.common.concurrent.SingleFlight;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.common.http.HttpClient.HttpResult;
import com.nnm.bot.common.response.PageResult;
import com.nnm.bot.core.metrics.BotMetrics;
import com.nnm.bot.warframe.constant.WarframeCacheNames;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemResolutionDTO;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeItemResolverService;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues;
import com.nnm.bot.warframe.persistent.official.pojo.dto.market.OfficialMarketItemDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.OfficialRivenWeaponDTO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.runtime.cache.WarframeCacheReader;
import com.nnm.bot.warframe.runtime.client.market.WarframeMarketApiClient;
import com.nnm.bot.warframe.runtime.config.market.WarframeMarketApiProperties;
import com.nnm.bot.warframe.runtime.config.riven.WarframeRivenMarketProperties;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.AuctionType;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.MarketErrorCode;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.PresenceStatus;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.RivenMasteryWindow;
import com.nnm.bot.warframe.runtime.constant.WarframeRankingCategory;
import com.nnm.bot.warframe.runtime.mapper.market.WarframeMarketItemMapper;
import com.nnm.bot.warframe.runtime.pojo.dto.market.MarketStatisticDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeAuctionWeaponDetailsDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionEntryDTO.AttributeDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionEntryDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionPageDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionSnapshotDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionWeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemSetDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemSummaryDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketOrderDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketOrderEntryDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketOrderPageDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketOrderSnapshotDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketStatisticsDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketUserDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketListingDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenPriceSampleDTO;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketAuctionQuery;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketOrderQuery;
import com.nnm.bot.warframe.runtime.rawdata.market.MarketResponseRawData.AttributeRawData;
import com.nnm.bot.warframe.runtime.rawdata.market.MarketResponseRawData.AuctionItemRawData;
import com.nnm.bot.warframe.runtime.rawdata.market.MarketResponseRawData.AuctionRawData;
import com.nnm.bot.warframe.runtime.rawdata.market.MarketResponseRawData.ItemRawData;
import com.nnm.bot.warframe.runtime.rawdata.market.MarketResponseRawData.ItemSetRawData;
import com.nnm.bot.warframe.runtime.rawdata.market.MarketResponseRawData.OrderRawData;
import com.nnm.bot.warframe.runtime.rawdata.market.MarketResponseRawData.PayloadRawData;
import com.nnm.bot.warframe.runtime.rawdata.market.MarketResponseRawData.StatisticRawData;
import com.nnm.bot.warframe.runtime.rawdata.market.MarketResponseRawData.UserRawData;
import com.nnm.bot.warframe.runtime.rawdata.market.MarketResponseRawData;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketService;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.Resource;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import org.springframework.core.task.AsyncTaskExecutor;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Warframe Market 统一业务服务：接收查询对象，完成缓存、响应解析、筛选和分页。 HTTP 地址及请求头仅由 ApiClient 管理，命令语法和摘要仅由 Plugin 处理。
 */
@Slf4j
@Service
public class WarframeMarketServiceImpl implements WarframeMarketService {
    /** 可选的本机运行指标。 */
    @Autowired(required = false)
    private MeterRegistry meterRegistry;
    private final SingleFlight<OrderKey, Optional<WarframeMarketOrderSnapshotDTO>> orders = new SingleFlight<>();
    private final SingleFlight<AuctionKey, Optional<WarframeMarketAuctionSnapshotDTO>> auctions = new SingleFlight<>();

    /** 挂单不能跨平台共享。 */
    private record OrderKey(String slug, String platform) {
    }

    /** 所有上游筛选条件共同决定拍卖请求。 */
    private record AuctionKey(String type, String weapon, String platform, List<String> positive,
        List<String> negative) {
    }

    /** 拍卖命令每页最多展示五单，避免 QQ 消息和图片过长。 */
    private static final int AUCTION_PAGE_SIZE = 5;
    private static final int RIVEN_AUCTION_PAGE_SIZE = 6;
    /** Warframe Market v1 搜索一次暴露的挂牌数量。 */
    private static final int RIVEN_LISTING_WINDOW_LIMIT = 100;

    /** 补查独立于入站命令线程，实际 HTTP 请求仍由共享主机限流器放行。 */
    @Resource
    private AsyncTaskExecutor rivenSearchWindowExecutor;
    @Resource
    private WarframeMarketApiClient warframeMarketApiClient;
    @Resource
    private ObjectMapper objectMapper;
    @Resource
    private WarframeMarketItemMapper warframeMarketItemMapper;
    /** 为正常订单查询提供已采纳的商品详情，避免一次额外的同步 Market 请求。 */
    @Resource
    private WarframeOfficialLookupService warframeOfficialLookupService;
    /** 使用市场目录提供的游戏物品完整路径定位已采纳的说明。 */
    @Resource
    private WarframeItemResolverService warframeItemResolverService;
    @Resource
    private WarframeCacheReader warframeCacheReader;
    @Resource
    private CacheManager cacheManager;
    @Resource
    private WarframeMarketApiProperties warframeMarketApiProperties;
    /** 最近挂牌的时间窗口，与价格走势的采样条件独立。 */
    @Resource
    private WarframeRivenMarketProperties warframeRivenMarketProperties;
    /** 使用同一时点校验挂牌创建时间与采样窗口。 */
    @Resource(name = "warframeClock")
    private Clock clock;

    /**
     * 订单 API 返回全量挂单，分页必须在可见性、在线状态及等级筛选之后执行。
     *
     * @param warframeMarketOrderQuery 当前业务的查询条件。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    @Override
    public Optional<WarframeMarketOrderPageDTO> queryOrders(WarframeMarketOrderQuery warframeMarketOrderQuery) {
        Objects.requireNonNull(warframeMarketOrderQuery, "warframeMarketOrderQuery");
        long started = System.nanoTime();
        Optional<WarframeMarketOrderSnapshotDTO> orderSnapshot =
            fetchOrders(warframeMarketOrderQuery.marketSlug(), warframeMarketOrderQuery.platform());
        long ordersReady = System.nanoTime();
        return orderSnapshot.map(snapshot -> {
            Optional<WarframeMarketItemDTO> adoptedItem = orderDetails(warframeMarketOrderQuery.marketSlug());
            long detailsReady = System.nanoTime();
            WarframeMarketItemDTO warframeMarketItem = adoptedItem.orElse(snapshot.item());
            List<WarframeMarketItemSummaryDTO> setItems = List.of();
            if (warframeMarketOrderQuery.includeSetDetails() && (BooleanUtil.isTrue(warframeMarketItem.setRoot())
                || CollUtil.isNotEmpty(warframeMarketItem.setParts()))) {
                try {
                    setItems = fetchItemSet(warframeMarketOrderQuery.marketSlug()).map(
                        set -> set.items().stream().map(item -> WarframeMarketItemSummaryDTO.from(item, null)).toList())
                        .orElseGet(List::of);
                } catch (RuntimeException exception) {
                    // 部件详情是增强数据；上游故障时仍返回已获得的有效订单。
                    log.warn("Unable to load market set for [{}]", warframeMarketOrderQuery.marketSlug(), exception);
                }
            }
            log.info("市场订单数据就绪 订单读取ms={} 本地详情ms={} 套装补充ms={} 挂单数={}",
                TimeUnit.NANOSECONDS.toMillis(ordersReady - started),
                TimeUnit.NANOSECONDS.toMillis(detailsReady - ordersReady),
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - detailsReady), snapshot.orders().size());
            Integer maxRank = warframeMarketItem.maxRank() == null ? snapshot.maxRank() : warframeMarketItem.maxRank();
            List<WarframeMarketOrderDTO> orders = snapshot.orders().stream()
                .filter(order -> warframeMarketOrderQuery.filter().accepts(order.orderType()))
                .filter(WarframeMarketOrderDTO::visible)
                .filter(order -> PresenceStatus.fromCode(order.user().status()).isVisible())
                .filter(
                    order -> matchesMaxRank(warframeMarketOrderQuery.maxLevel(), maxRank, warframeMarketItem, order))
                .sorted(Comparator.comparing((WarframeMarketOrderDTO order) -> !"sell".equals(order.orderType()))
                    .thenComparingLong(
                        order -> "sell".equals(order.orderType()) ? order.platinum() : -(long)order.platinum())
                    .thenComparing(order -> order.user().ingameName()))
                .toList();
            PageResult<WarframeMarketOrderDTO> selected = PageResult.slice(orders, warframeMarketOrderQuery.page(),
                warframeMarketApiProperties.getOrderPageSize());
            PageResult<WarframeMarketOrderEntryDTO> page = selected.mapRecords(WarframeMarketOrderEntryDTO::from);
            String name = warframeMarketItem.localizedName("zh-hans");
            if (CharSequenceUtil.isBlank(name))
                name = snapshot.itemName();
            if (CharSequenceUtil.isBlank(name))
                name = warframeMarketOrderQuery.itemInput();
            String description = adoptedItem.map(WarframeMarketItemMapper::localizedDescription).orElse(null);
            return new WarframeMarketOrderPageDTO(name, warframeMarketOrderQuery.itemInput(),
                warframeMarketOrderQuery.marketSlug(), snapshot.platform(), warframeMarketOrderQuery.filter(),
                warframeMarketOrderQuery.maxLevel(), maxRank, page, price(orders, "sell"), price(orders, "buy"),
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
            warframeOfficialLookupService.records(WarframeOfficialDataDomain.MARKET_ITEM, List.of(key)).get(key);
        if (record == null || !(record.data() instanceof OfficialMarketItemDTO item))
            return Optional.empty();
        String description = null;
        try {
            description = adoptedItemDescription(item);
        } catch (RuntimeException failure) {
            // 游戏说明是商品资料中的可选字段，不能影响已确认的商品身份。
            log.warn("已采纳商品的游戏说明不可用 商品={}", key, failure);
        }
        return Optional.of(warframeMarketItemMapper.fromOfficial(item, description));
    }

    /** 用已采纳市场映射的完整游戏路径找简介和效果，不按可能重名的显示名称猜测物品身份。 */
    private String adoptedItemDescription(OfficialMarketItemDTO officialMarketItemDTO) {
        String gameRef = CharSequenceUtil.firstNonBlank(officialMarketItemDTO.getGameItemUniqueName(),
            officialMarketItemDTO.getGameRef());
        if (CharSequenceUtil.isBlank(gameRef) || !gameRef.startsWith("/Lotus/"))
            return null;
        String key = norm(gameRef);
        WarframeOfficialDataDomain taggedDomain = switch (WarframeRankingCategory
            .classify(Set.copyOf(CollUtil.emptyIfNull(officialMarketItemDTO.getTags())))) {
            case ARCANE -> WarframeOfficialDataDomain.ARCANE;
            case MOD -> WarframeOfficialDataDomain.UPGRADE;
            default -> null;
        };
        WarframeOfficialRecordReadDTO gameItem =
            taggedDomain == null ? null : warframeOfficialLookupService.records(taggedDomain, List.of(key)).get(key);
        if (gameItem == null)
            gameItem = exactGameRecord(gameRef);
        String description = WarframeMarketItemMapper.gameDescription(gameItem);
        if (CharSequenceUtil.isNotBlank(description))
            return description;
        WarframeOfficialRecordReadDTO localization =
            warframeOfficialLookupService.records(WarframeOfficialDataDomain.ITEM_LOCALIZATION, List.of(key)).get(key);
        return WarframeMarketItemMapper.gameDescription(localization);
    }

    /** 精确路径须在已有物品索引中唯一命中，才读取身份所属的数据集。 */
    private WarframeOfficialRecordReadDTO exactGameRecord(String gameRef) {
        WarframeItemResolutionDTO identifiedItem = warframeItemResolverService.resolveExact(gameRef);
        if (identifiedItem == null || !identifiedItem.found())
            return null;
        WarframeItemDTO itemIdentity = identifiedItem.item();
        WarframeOfficialDataDomain domain = WarframeOfficialDataDomain.fromCode(itemIdentity.getDomainCode());
        if (domain == WarframeOfficialDataDomain.OTHER || itemIdentity.getId() == null)
            return null;
        return warframeOfficialLookupService.recordsByIds(domain, List.of(itemIdentity.getId()))
            .get(itemIdentity.getId());
    }

    /**
     * 正负词条交给上游过滤，本地只处理展示排序与分页。
     *
     * @param warframeMarketAuctionQuery 当前业务的查询条件。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    @Override
    public Optional<WarframeMarketAuctionPageDTO> queryAuctions(WarframeMarketAuctionQuery warframeMarketAuctionQuery) {
        Objects.requireNonNull(warframeMarketAuctionQuery, "warframeMarketAuctionQuery");
        List<String> negativeStats = warframeMarketAuctionQuery.negativeStats();
        boolean requireNegative = warframeMarketAuctionQuery.requireNegative();
        List<String> negativeFilter =
            requireNegative && CollUtil.isEmpty(negativeStats) ? List.of("has") : negativeStats;
        Optional<WarframeMarketAuctionSnapshotDTO> auctionSnapshot = searchAuctions(warframeMarketAuctionQuery.type(),
            warframeMarketAuctionQuery.weaponSlug(), warframeMarketAuctionQuery.positiveStats(), negativeFilter);
        return auctionSnapshot.map(snapshot -> {
            boolean riven = AuctionType.RIVEN.getCode().equals(warframeMarketAuctionQuery.type());
            // 在线和离线共用原始快照，先确定卖家范围和负词条，再排序分页。
            List<WarframeMarketAuctionEntryDTO> auctions = snapshot.auctions().stream()
                .filter(row -> !riven || (warframeMarketAuctionQuery.offlineOnly()
                    ? PresenceStatus.fromCode(row.status()) == PresenceStatus.OFFLINE : onlineRiven(row)))
                .filter(row -> !requireNegative || hasNegative(row))
                .sorted(Comparator
                    .comparing(WarframeMarketServiceImpl::auctionPrice, Comparator.nullsLast(Integer::compareTo))
                    .thenComparing(WarframeMarketAuctionEntryDTO::id))
                .toList();
            int pageSize = riven ? RIVEN_AUCTION_PAGE_SIZE : AUCTION_PAGE_SIZE;
            return new WarframeMarketAuctionPageDTO(warframeMarketAuctionQuery.type(),
                warframeMarketAuctionQuery.weaponName(), warframeMarketAuctionQuery.weaponSlug(),
                warframeMarketAuctionQuery.positiveStats(), negativeStats,
                PageResult.slice(auctions, warframeMarketAuctionQuery.page(), pageSize), requireNegative);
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
        String normalizedPlatform =
            blank(platform) ? norm(warframeMarketApiClient.configuredMarketPlatform()) : norm(platform);
        OrderKey key = new OrderKey(normalizedSlug, normalizedPlatform);
        // 在并发合并窗口内查缓存，避免同时未命中后重复回源。筛选、排序和分页仍逐次执行。
        return orders.load(key, () -> {
            Cache cache = Objects.requireNonNull(cacheManager.getCache(WarframeCacheNames.MARKET_ORDERS));
            WarframeMarketOrderSnapshotDTO snapshot = cache.get(key, WarframeMarketOrderSnapshotDTO.class);
            if (snapshot != null) {
                BotMetrics.event(meterRegistry, "order.hit");
                return Optional.of(snapshot);
            }
            BotMetrics.event(meterRegistry, "order.fetch");
            Optional<WarframeMarketOrderSnapshotDTO> loaded = loadOrders(normalizedSlug, normalizedPlatform);
            loaded.filter(value -> blank(value.error())).ifPresent(value -> cache.put(key, value));
            return loaded;
        }, () -> {
            BotMetrics.event(meterRegistry, "order.join");
            log.info("市场订单复用同商品的在途请求");
        });
    }

    /**
     * 从市场接口读取订单并转换为非受管订单快照。
     *
     * @param slug 市场物品的地址标识。
     * @param platform 市场或官方接口使用的平台代码。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    private Optional<WarframeMarketOrderSnapshotDTO> loadOrders(String slug, String platform) {
        // 只有实际发起查询的一方记录请求耗时，包含共享限流许可等待，不记录地址或响应内容。
        long started = System.nanoTime();
        HttpResult httpResult = warframeMarketApiClient.fetchMarketOrdersResult(slug, platform);
        log.info("市场订单回源结束 状态={} 请求ms={}", httpResult == null ? null : httpResult.statusCode(),
            TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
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
        WarframeMarketItemDTO details = warframeMarketItemMapper.parse(itemRawData);
        String name = details.localizedName("zh-hans");
        if (CharSequenceUtil.isBlank(name))
            name = details.localizedName("en");
        return Optional.of(new WarframeMarketOrderSnapshotDTO(name, details.maxRank(),
            blank(platform) ? warframeMarketApiClient.configuredMarketPlatform() : platform, orders, httpResult.body(),
            details, root.getApiVersion(), error(root.getError())));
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
        HttpResult response = warframeMarketApiClient.fetchMarketItemSetResult(CharSequenceUtil.trim(slug));
        if (!success(response))
            return Optional.empty();
        MarketResponseRawData<ItemSetRawData> root =
            readResponse(response, objectMapper.constructType(ItemSetRawData.class), slug);
        ItemSetRawData itemSetRawData = root.getData();
        if (itemSetRawData == null || itemSetRawData.getItems() == null)
            return Optional.empty();
        return Optional.of(new WarframeMarketItemSetDTO(itemSetRawData.getId(),
            itemSetRawData.getItems().stream().map(warframeMarketItemMapper::parse).toList(), root.getApiVersion(),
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
        HttpResult response = warframeMarketApiClient.fetchMarketItemsResult();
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
            List<WarframeMarketAuctionWeaponDTO> items =
                parseCatalog(warframeMarketApiClient.fetchAuctionWeaponsResult(normalized)).stream()
                    .map(item -> new WarframeMarketAuctionWeaponDTO(item.slug(), item.gameRef(),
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
        return CollUtil.isEmpty(values) ? List.of() : values.stream().map(warframeMarketItemMapper::parse).toList();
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
        AuctionKey key = new AuctionKey(norm(type), norm(weapon),
            norm(warframeMarketApiClient.configuredMarketPlatform()), normalize(positive), normalize(negative));
        return auctions.load(key, () -> {
            Cache cache = Objects.requireNonNull(cacheManager.getCache(WarframeCacheNames.MARKET_AUCTIONS));
            WarframeMarketAuctionSnapshotDTO snapshot = cache.get(key, WarframeMarketAuctionSnapshotDTO.class);
            if (snapshot != null) {
                BotMetrics.event(meterRegistry, "auction.hit");
                return Optional.of(snapshot);
            }
            BotMetrics.event(meterRegistry, "auction.fetch");
            return loadAuctions(key, cache);
        }, () -> BotMetrics.event(meterRegistry, "auction.join"));
    }

    /**
     * 紫卡保留首批离线挂牌，按筛选结果决定是否展示；其他拍卖仅保留在线单。
     *
     * @param key 完整的上游筛选条件。
     * @param cache 仅在所有必要窗口成功时写入拍卖快照。
     */
    private Optional<WarframeMarketAuctionSnapshotDTO> loadAuctions(AuctionKey key, Cache cache) {
        boolean complete = true;
        HttpResult response =
            warframeMarketApiClient.fetchAuctionSearchResult(key.type(), key.weapon(), key.positive(), key.negative());
        if (!success(response))
            return Optional.empty();
        List<AuctionRawData> first = auctionRows(response, key.weapon());
        boolean riven = AuctionType.RIVEN.getCode().equals(key.type());
        List<WarframeMarketAuctionEntryDTO> auctions =
            first.stream().filter(row -> riven || online(row)).map(this::parseAuction).toList();
        // 窗口未截满时已取得全部结果。截满时按符合条件的不同挂牌计数，避免少量在线单阻止补查。
        boolean requireNegative = key.negative().equals(List.of("has"));
        if (riven && first.size() == RIVEN_LISTING_WINDOW_LIMIT
            && auctions.stream().filter(WarframeMarketServiceImpl::onlineRiven)
                .filter(row -> !requireNegative || hasNegative(row)).map(WarframeMarketAuctionEntryDTO::id).distinct()
                .limit(RIVEN_AUCTION_PAGE_SIZE).count() < RIVEN_AUCTION_PAGE_SIZE) {
            Map<String, WarframeMarketAuctionEntryDTO> unique = new LinkedHashMap<>();
            auctions.forEach(row -> unique.putIfAbsent(row.id(), row));
            // 先提交两个窗口，再按固定顺序合并。仅当前线程修改结果集，单个窗口失败不丢弃其他结果。
            Map<RivenMasteryWindow, CompletableFuture<HttpResult>> windows = new LinkedHashMap<>();
            for (RivenMasteryWindow window : RivenMasteryWindow.values()) {
                try {
                    windows.put(window, rivenSearchWindowExecutor.submitCompletable(() -> warframeMarketApiClient
                        .fetchRivenSearchWindow(key.weapon(), key.positive(), key.negative(), window)));
                } catch (RejectedExecutionException busy) {
                    complete = false;
                    log.debug("紫卡补查执行器已满 商品={} 窗口={}", key.weapon(), window);
                }
            }
            for (Map.Entry<RivenMasteryWindow, CompletableFuture<HttpResult>> entry : windows.entrySet()) {
                try {
                    HttpResult extra = entry.getValue().join();
                    if (!success(extra)) {
                        complete = false;
                        continue;
                    }
                    for (AuctionRawData row : auctionRows(extra, key.weapon())) {
                        unique.put(row.getId(), parseAuction(row));
                    }
                } catch (CompletionException | SystemException failure) {
                    complete = false;
                    log.warn("紫卡段位补查失败，保留其他窗口结果 商品={} 窗口={}", key.weapon(), entry.getKey(), failure);
                }
            }
            auctions = List.copyOf(unique.values());
        }
        WarframeMarketAuctionSnapshotDTO snapshot =
            new WarframeMarketAuctionSnapshotDTO(key.type(), key.weapon(), auctions, key.positive(), key.negative());
        if (complete)
            cache.put(key, snapshot);
        return Optional.of(snapshot);
    }

    /** 保留原始条数以判定上游是否截断。 */
    private List<AuctionRawData> auctionRows(HttpResult response, String slug) {
        MarketResponseRawData<Void> root = readResponse(response, objectMapper.constructType(Void.class), slug);
        if (root.getPayload() == null || root.getPayload().getAuctions() == null)
            throw new WarframeMarketDataException("市场响应缺少拍卖数组：" + slug, null);
        if (root.getError() != null)
            throw new WarframeMarketDataException("市场拍卖响应包含错误：" + slug, null);
        return root.getPayload().getAuctions();
    }

    /** 紫卡只接受市场明确返回的在线、游戏中状态。 */
    private static boolean onlineRiven(WarframeMarketAuctionEntryDTO auction) {
        PresenceStatus status = PresenceStatus.fromCode(auction.status());
        return status == PresenceStatus.ONLINE || status == PresenceStatus.IN_GAME;
    }

    /** 补查计数和展示都需要核实「负任意」。 */
    private static boolean hasNegative(WarframeMarketAuctionEntryDTO auction) {
        return auction.item().attributes().stream().anyMatch(attribute -> !attribute.positive());
    }

    /** 其他拍卖沿用原有可见性策略。 */
    private boolean online(AuctionRawData row) {
        return row.getOwner() == null || PresenceStatus.fromCode(row.getOwner().getStatus()).isVisible();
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
        HttpResult response = warframeMarketApiClient.fetchRivenListingWindow(slug, window);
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
        Instant cutoff = now.minus(warframeRivenMarketProperties.getListingAge());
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
            // 只复用已有直售响应中的卖家 ID。工作窗口按武器族隔离指纹，缺失身份不剔除挂牌。
            String sellerId = raw.getOwner().getId();
            Long sellerFingerprint = blank(sellerId) ? null
                : HashUtil.murmur64((slug + ":" + sellerId.strip()).getBytes(StandardCharsets.UTF_8));
            listings.putIfAbsent(raw.getId(), new WarframeRivenMarketListingDTO(raw.getId(), raw.getBuyoutPrice(),
                Set.copyOf(positive), Set.copyOf(negative), created, sellerFingerprint));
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
        return warframeMarketApiClient.configuredMarketPlatform();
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
        HttpResult response = warframeMarketApiClient.fetchRivenLowPriceListings(slug);
        if (!success(response))
            return Optional.empty();
        MarketResponseRawData<Void> root = readResponse(response, objectMapper.constructType(Void.class), slug);
        if (root.getPayload() == null || root.getPayload().getAuctions() == null)
            return Optional.empty();
        Instant observedAt = clock.instant();
        Instant cutoff = observedAt.minus(warframeRivenMarketProperties.getLowPriceListingAge());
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
            HttpResult response = warframeMarketApiClient.fetchMarketStatisticsResult(marketSlug);
            if (response != null && response.statusCode() == HttpStatus.NOT_FOUND.value())
                throw new BusinessException(MarketErrorCode.ITEM_NOT_FOUND);
            return loadStatistics(marketSlug, response, false);
        });
    }

    /** {@inheritDoc} 后台只持久化计算结果，避免整批统计挤占实时市场缓存。 */
    @Override
    public Optional<WarframeMarketStatisticsDTO> fetchRankingStatistics(String slug) {
        HttpResult response = warframeMarketApiClient.fetchMarketStatisticsResult(slug);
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
    private Optional<WarframeMarketStatisticsDTO> loadStatistics(String slug, HttpResult response,
        boolean rankingWindow) {
        if (!success(response))
            return Optional.empty();
        MarketResponseRawData<Void> root = readResponse(response, objectMapper.constructType(Void.class), slug);
        PayloadRawData payload = root.getPayload();
        if (payload == null || payload.getStatisticsClosed() == null
            || (rankingWindow && (payload.getStatisticsClosed().getDays90() == null
                || payload.getStatisticsClosed().getHours48() == null)))
            return Optional.empty();
        return Optional.of(new WarframeMarketStatisticsDTO(slug, warframeMarketApiClient.configuredMarketPlatform(),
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
        for (String name : List.of(WarframeCacheNames.METADATA, WarframeCacheNames.MARKET_STATISTICS,
            WarframeCacheNames.MARKET_ORDERS, WarframeCacheNames.MARKET_AUCTIONS)) {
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
        return warframeCacheReader.get(cacheName, key, loader);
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
     * @param warframeMarketItemDTO 当前物品或集合成员。
     * @param order 成员在输入集合中的位置。
     * @return 满足订单等级是否满足当前最高等级筛选时为真，否则为假。
     */
    private static boolean matchesMaxRank(boolean requested, Integer maxRank,
        WarframeMarketItemDTO warframeMarketItemDTO, WarframeMarketOrderDTO order) {
        if (!requested)
            return true;
        Integer maxAmberStars = warframeMarketItemDTO.maxAmberStars();
        Integer maxCyanStars = warframeMarketItemDTO.maxCyanStars();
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
            owner.getReputation(), auctionRawData.getStartingPrice(), auctionRawData.getBuyoutPrice(),
            auctionRawData.getTopBid(), BooleanUtil.isTrue(auctionRawData.getDirectSell()), auctionRawData.getCreated(),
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

    /** 按游戏路径查询，只有紫卡缺少武器图时才补查裂罅目录。 */
    @Override
    public Optional<WarframeAuctionWeaponDetailsDTO> auctionWeaponDetails(String gameRef, AuctionType auctionType) {
        String key = CharSequenceUtil.trimToEmpty(gameRef).toLowerCase(Locale.ROOT);
        if (key.isEmpty())
            return Optional.empty();
        WarframeOfficialRecordReadDTO weapon =
            warframeOfficialLookupService.records(WarframeOfficialDataDomain.WEAPON, List.of(key)).get(key);
        String icon = weapon == null ? null : WarframeOfficialValues.iconUrl(weapon.data());
        if (auctionType == AuctionType.RIVEN && CharSequenceUtil.isBlank(icon)) {
            WarframeOfficialRecordReadDTO riven =
                warframeOfficialLookupService.records(WarframeOfficialDataDomain.RIVEN_WEAPON, List.of(key)).get(key);
            if (riven != null && riven.data() instanceof OfficialRivenWeaponDTO details)
                icon = details.getIconUrl();
        }
        return weapon == null && CharSequenceUtil.isBlank(icon) ? Optional.empty()
            : Optional.of(new WarframeAuctionWeaponDetailsDTO(icon, WarframeMarketItemMapper.gameDescription(weapon)));
    }
}
