package com.nnm.bot.warframe.persistent.official.service.rewards.impl;

import cn.hutool.core.text.CharSequenceUtil;

import static com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.OFFICIAL_SOURCE_CODE;
import static com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues.*;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.OfficialRewardPoolDTO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.rewards.WarframeRewardPoolVO.EntryVO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.persistent.official.service.rewards.WarframeRewardPoolService;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.springframework.stereotype.Service;
import com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.OfficialRewardPoolDTO.StagesDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.OfficialRewardPoolDTO.StagesItemReferencesDTO;

/** 使用官方轻量索引筛选奖池，再按需读取阶段明细。 */
@Service
public class WarframeRewardPoolServiceImpl implements WarframeRewardPoolService {
    /** 读取当前已采纳的官方记录和名称索引。 */
    @Resource
    private WarframeOfficialLookupService warframeOfficialLookupService;

    /** 只从名称索引取业务键，避免遍历全部奖池明细。 */
    @Override
    public List<String> availablePoolKeys() {
        return warframeOfficialLookupService.nameIndex(WarframeOfficialDataDomain.REWARD_POOL).items().values().stream()
            .map(row -> row.bkey()).toList();
    }

    /**
     * 按给定业务条件查询奖励池。
     *
     * @param keyword 筛选使用的关键词。
     * @param stage 阶段。
     * @return 当前资料的单条展示内容组成的列表。
     */
    @Override
    public List<EntryVO> find(String keyword, Integer stage) {
        List<EntryVO> result = new ArrayList<>();
        String query = keyword == null ? "" : CharSequenceUtil.trim(keyword).toLowerCase(Locale.ROOT);
        List<String> keys = warframeOfficialLookupService.nameIndex(WarframeOfficialDataDomain.REWARD_POOL).items()
            .values().stream().filter(row -> (row.bkey() + " " + row.officialName() + " " + row.localizedName())
                .toLowerCase(Locale.ROOT).contains(query))
            .map(row -> row.bkey()).toList();
        for (WarframeOfficialRecordReadDTO root : warframeOfficialLookupService
            .records(WarframeOfficialDataDomain.REWARD_POOL, keys).values()) {
            collect(root.bkey(), name(root), (OfficialRewardPoolDTO)root.data(), stage, result);
        }
        return result;
    }

    /**
     * 按引用键一次补查缺失奖励池，缓存命中不访问数据库。
     *
     * @param poolKeys 本次引用的奖励池键。
     * @return 本次需要的阶段奖励投影。
     */
    @Override
    public List<EntryVO> findAll(Collection<String> poolKeys) {
        List<EntryVO> result = new ArrayList<>();
        warframeOfficialLookupService.records(WarframeOfficialDataDomain.REWARD_POOL, poolKeys).values()
            .forEach(root -> collect(root.bkey(), name(root), (OfficialRewardPoolDTO)root.data(), null, result));
        return List.copyOf(result);
    }

    /**
     * 奖励池只有阶段数组和具体奖励条目两层，不再递归扫描任意对象。
     *
     * @param key 当前记录或字段的查找键。
     * @param name 当前业务对象的名称。
     * @param officialRewardPool 待处理的字段值。
     * @param filter 筛选。
     * @param rows 当前待处理的数据行。
     */
    private void collect(String key, String name, OfficialRewardPoolDTO officialRewardPool, Integer filter,
        List<EntryVO> rows) {
        int stage = 0;
        for (List<StagesDTO> members : values(officialRewardPool.getStages())) {
            if (filter == null || filter.equals(stage))
                for (StagesDTO reward : values(members)) {
                    List<StagesItemReferencesDTO> references =
                        values(reward.getItemReferences()).stream().filter(Objects::nonNull).toList();
                    StagesItemReferencesDTO reference = references.size() == 1 ? references.getFirst() : null;
                    String itemName = reference == null ? reward.getType()
                        : first(reference.getNameZh(), reference.getNameEn(), reference.getName(), reward.getType());
                    rows.add(new EntryVO(key, name, stage, first(reward.getType()), itemName,
                        integer(reward.getItemCount()), reward.getProbability(), first(reward.getRarity()), false,
                        OFFICIAL_SOURCE_CODE, "ROOT_SELECTED", reference == null ? null : reference.getIconUrl()));
                }
            stage++;
        }
    }
}
