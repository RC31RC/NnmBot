package com.nnm.bot.warframe.runtime.service.market;

import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.AuctionType;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.RivenMasteryWindow;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeAuctionWeaponDetailsDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionPageDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionSnapshotDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionWeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemSetDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketOrderPageDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketOrderSnapshotDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketStatisticsDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketListingDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenPriceSampleDTO;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketAuctionQuery;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketOrderQuery;
import java.util.List;
import java.util.Optional;

/**
 * Warframe Market 领域服务。
 *
 * <p>
 * 该接口是命令层访问 Warframe Market 的唯一应用入口，统一承载物品目录、 订单和紫卡、玄骸/姐妹拍卖查询。HTTP 请求头、协议版本、响应解析和缓存由 实现层及
 * {@code WarframeMarketApiClient} 负责，插件只负责命令参数和展示投影。
 * </p>
 */
public interface WarframeMarketService {

    /**
     * 查询可见、在线订单，按买卖方向和满级条件筛选后返回指定页。
     *
     * @param warframeMarketOrderQuery 当前业务的查询条件。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    Optional<WarframeMarketOrderPageDTO> queryOrders(WarframeMarketOrderQuery warframeMarketOrderQuery);

    /**
     * 查询紫卡或玄骸/姐妹拍卖，并返回价格升序的指定页。
     *
     * @param warframeMarketAuctionQuery 当前业务的查询条件。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    Optional<WarframeMarketAuctionPageDTO> queryAuctions(WarframeMarketAuctionQuery warframeMarketAuctionQuery);

    /**
     * 取得指定物品和平台的市场订单快照。
     *
     * @param itemUrlName 物品地址名称。
     * @param platform 市场或官方接口使用的平台代码。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    Optional<WarframeMarketOrderSnapshotDTO> fetchOrders(String itemUrlName, String platform);

    /**
     * 从已采纳的 NNM 目录读取商品展示资料。有强化等级的商品优先使用已确认的满级效果。
     *
     * @param slug 市场商品标识
     * @return 已采纳的商品展示资料，目录未命中时为空
     */
    Optional<WarframeMarketItemDTO> itemDetails(String slug);

    /**
     * 取得市场套装及其部件详情。
     *
     * @param slug 市场物品的地址标识。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    Optional<WarframeMarketItemSetDTO> fetchItemSet(String slug);

    /**
     * 读取市场物品目录。
     *
     * @return 市场物品的非受管详情组成的列表。
     */
    List<WarframeMarketItemDTO> fetchItems();

    /**
     * 拍卖专用武器目录；其 slug 不能与普通商品或 Prime 套装 slug 混用。
     *
     * @param type 目标业务类型。
     * @return 市场物品的非受管详情组成的列表。
     */
    List<WarframeMarketAuctionWeaponDTO> fetchAuctionWeapons(String type);

    /**
     * 查询指定物品及词条条件的市场拍卖。
     *
     * @param type 目标业务类型。
     * @param weaponUrlName 武器地址名称。
     * @param positiveStats 正面词条统计集合。
     * @param negativeStats 负面词条统计集合。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    Optional<WarframeMarketAuctionSnapshotDTO> searchAuctions(String type, String weaponUrlName,
        List<String> positiveStats, List<String> negativeStats);

    /**
     * @param weaponSlug 已确认的市场紫卡家族编码
     * @param window 按账号段位划出的互补采样范围
     * @return 符合时效与条目身份的高价直售样本；上游不可用时为空
     */
    Optional<List<WarframeRivenMarketListingDTO>> rivenListingWindow(String weaponSlug, RivenMasteryWindow window);

    /**
     * 取得市场物品的成交统计。
     *
     * @param slug 市场物品的地址标识。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    Optional<WarframeMarketStatisticsDTO> fetchStatistics(String slug);

    /**
     * 后台行情采样只尝试一次，上游明确限流时抛出统计限流业务异常。
     *
     * @param slug 已采纳的市场商品编码
     * @return 可用的统计窗口，其他上游故障时为空
     */
    Optional<WarframeMarketStatisticsDTO> fetchRankingStatistics(String slug);

    /** @return 当前配置的市场平台。 */
    String platform();

    /**
     * 读取低价窗口的公开一口价挂牌价格。
     *
     * @param weaponSlug 已确认的市场武器
     * @return 观测时间和价格，接口不可用时为空
     */
    Optional<WarframeRivenPriceSampleDTO> rivenPriceSample(String weaponSlug);

    /**
     * 清除当前业务使用的缓存区域。
     */
    void clearCache();

    /** 按已确认的游戏路径与拍卖类型读取武器图和说明，未收录时返回空。 */
    Optional<WarframeAuctionWeaponDetailsDTO> auctionWeaponDetails(String gameRef, AuctionType auctionType);
}
