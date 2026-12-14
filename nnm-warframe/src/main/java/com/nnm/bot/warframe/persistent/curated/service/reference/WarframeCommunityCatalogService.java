package com.nnm.bot.warframe.persistent.curated.service.reference;

import com.nnm.bot.warframe.persistent.curated.constant.WarframeCommunityMappingScope;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityRecordDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityRecordDTO.*;
import java.util.List;
import java.util.Map;

/** 从已采纳资料查询社区别名、解析映射与图片。 */
public interface WarframeCommunityCatalogService {
    /** 读取唯一的配图地址，缺失或存在多个目标时返回空。 */
    default String imageUrl(String role) {
        return imageUrl(mappingTargets(), role);
    }

    /** 同一批展示共用一份映射快照，避免刷新期间混用版本。 */
    String imageUrl(Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings, String role);

    /**
     * 读取社区人工维护的物品别名。
     *
     * @return 按当前条件筛选或转换后的数据集合。
     */
    List<WarframeCommunityRecordDTO<AliasDTO>> aliases();

    /**
     * 读取社区人工维护的术语及其中文解释。
     *
     * @return 按当前条件筛选或转换后的数据集合。
     */
    List<WarframeCommunityRecordDTO<TermDTO>> terms();

    /** @return 解析场景到原值与目标候选的单代社区快照。 */
    Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappingTargets();

    /**
     * 读取社区人工维护的仲裁节点精华资料。
     *
     * @return 按当前条件筛选或转换后的数据集合。
     */
    List<WarframeCommunityRecordDTO<EssenceDTO>> arbitrationEssences();

    /**
     * 读取社区人工维护的紫卡属性及组合别名。
     *
     * @return 按当前条件筛选或转换后的数据集合。
     */
    List<WarframeCommunityRecordDTO<RivenAliasDTO>> rivenAliases();

    /** @return 独立融合配方表的当前快照。 */
    List<RivenSpliceDTO> rivenSplices();

    /** @return 社区别名到目标名称，保留多目标候选。 */
    Map<String, List<String>> aliasTargets();

    /** @return 社区术语到英文目标名称，不保存官方记录副本。 */
    Map<String, List<String>> termTargets();
}
