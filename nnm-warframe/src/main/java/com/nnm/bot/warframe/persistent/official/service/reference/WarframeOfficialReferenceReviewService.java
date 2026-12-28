package com.nnm.bot.warframe.persistent.official.service.reference;

import java.util.Set;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.dto.world.WarframeOfficialRegionDTO;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** 社区资料与战绩统计核验正式数据，避免读取正在异步刷新的命令缓存。 */
public interface WarframeOfficialReferenceReviewService {
    /** 批量核对已采纳的官方业务键，禁止通过缓存接受已停用的引用。 */
    boolean containsKeys(WarframeOfficialDataDomain domain, Set<String> keys);

    /** 验证紫卡武器市场编码确实属于已采纳的官方武器。 */
    boolean containsWeaponSlugs(Set<String> slugs);

    /** 验证紫卡类别中确实存在可读取参数的官方标签。 */
    boolean containsRivenTags(Set<String> tags);

    /** 仅补充官方资源名无法唯一确定、且原名与物品双语资料吻合的奖励。 */
    boolean requiresRewardMappings(Map<String, String> rewards);

    /** 核对隔离库奖池及从零开始的非空奖励分组。 */
    boolean containsRewardGroups(Map<String, Integer> groups);

    /** 按小写奖池键返回有奖励的官方池名。 */
    Map<String, String> rewardPoolNames(Collection<String> keys);

    /** 返回批量核对战绩节点所需的星图资料。 */
    List<WarframeOfficialRegionDTO> regions();
}
