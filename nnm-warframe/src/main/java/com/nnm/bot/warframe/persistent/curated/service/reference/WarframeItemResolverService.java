package com.nnm.bot.warframe.persistent.curated.service.reference;

import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemNameDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemResolutionDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeMarketSearchTermDTO;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import java.util.List;

/** 共享名称、别名快照与按业务场景划分的查询入口。 */
public interface WarframeItemResolverService {
    /** 只展开完整别名或带限定词的别名，不加载任何官方目录。 */
    WarframeItemNameDTO resolveName(String input);

    /** 玩家主动查询未命中后生成保留版本、部件的搜索词。必须经目标目录复核，不用于鉴权或写入。 */
    WarframeItemNameDTO suggestQueryNames(String input, List<WarframeOfficialDataDomain> domains);

    /** 只有玩家查询可以在精确身份缺失时启用纠错，保留纠错来源和近分候选。 */
    WarframeItemResolutionDTO resolvePlayerName(String input);

    /** 只读检索未命中后的别名建议。输出保留版本和部件的查询词，由调用方在目标目录再次核实。 */
    List<String> suggestAliasNames(String input);

    /** 按玩家俗称的类名收集别名目标，只供调用方在指定的商品类别内再次核实。 */
    List<String> aliasTargetsBySuffix(String suffix);

    /** 核对公开名称、别名及可还原全名的赋能简称，保留跨类歧义，不接受内部路径尾段。 */
    WarframeItemResolutionDTO resolvePublicName(String input);

    /** 在公开武器名称中查找高可信错字及省写候选，只用于读查询的最后一轮消歧。 */
    List<WarframeOfficialNameDTO> suggestWeaponNames(String input);

    /** 只在指定资料域核对公开名称，先精确查找，普通关键词未命中时保留片段搜索。 */
    List<WarframeOfficialNameDTO> searchNames(String input, List<WarframeOfficialDataDomain> domains);

    /**
     * 解析引用或输入对应的实际业务对象。
     *
     * @param input 待解析或校验的输入。
     * @return 游戏资料物品解析状态对象。
     */
    WarframeItemResolutionDTO resolve(String input);

    /**
     * 按已规范化的完整身份执行精确解析。
     *
     * @param input 待解析或校验的输入。
     * @return 游戏资料物品解析状态对象。
     */
    WarframeItemResolutionDTO resolveExact(String input);

    /**
     * 结合官方名称、译名与社区别名生成市场查询候选词。
     *
     * @param input 待解析或校验的输入。
     * @return 带匹配来源的市场候选词
     */
    List<WarframeMarketSearchTermDTO> marketSearchTerms(String input);

    /**
     * 结合官方紫卡武器定义及别名生成拍卖武器查询候选词。
     *
     * @param input 待解析或校验的输入。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    List<String> auctionWeaponSearchTerms(String input);

    /**
     * 提前建立本实例物品解析索引，减少首个命令的加载等待。
     */
    void warmUp();
}
