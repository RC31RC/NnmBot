package com.nnm.bot.warframe.persistent.official.service.reference.impl;

import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.OfficialDropTableDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.world.OfficialRegionDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.world.WarframeOfficialRegionDTO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialRecordReadService;
import com.nnm.bot.warframe.persistent.official.service.reference.WarframeOfficialReferenceReviewService;
import jakarta.annotation.Resource;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;

/** 映射审核直接读取当前事务中的已采纳资料。 */
@Service
public class WarframeOfficialReferenceReviewServiceImpl implements WarframeOfficialReferenceReviewService {
    /** 批量选择已启用、优先级最高的业务记录。 */
    @Resource
    private WarframeOfficialRecordReadService warframeOfficialRecordReadService;

    /** {@inheritDoc} */
    @Override
    public Map<String, String> rewardPoolNames(Collection<String> keys) {
        Map<String, String> pools = new HashMap<>();
        for (WarframeOfficialRecordReadDTO record : warframeOfficialRecordReadService
            .recordsByKeys(WarframeOfficialDataDomain.DROP_TABLE, keys)) {
            if (record.data() instanceof OfficialDropTableDTO pool && pool.getSourceName() != null
                && pool.getRewards() != null && !pool.getRewards().isEmpty())
                pools.put(record.bkey().toLowerCase(Locale.ROOT), pool.getSourceName());
        }
        return Map.copyOf(pools);
    }

    /**
     * 读取已采纳的星系和节点资料，供引用解析与展示使用。
     *
     * @return 按当前条件筛选或转换后的数据集合。
     */
    @Override
    public List<WarframeOfficialRegionDTO> regions() {
        return warframeOfficialRecordReadService.records(WarframeOfficialDataDomain.REGION).stream().map(record -> {
            OfficialRegionDTO officialRegion = (OfficialRegionDTO)record.data();
            return new WarframeOfficialRegionDTO(record, officialRegion.getSystemName(),
                officialRegion.getZhSystemName(), integer(officialRegion.getSystemIndex()),
                integer(officialRegion.getNodeType()), integer(officialRegion.getMasteryReq()),
                integer(officialRegion.getMinEnemyLevel()), integer(officialRegion.getMaxEnemyLevel()));
        }).toList();
    }

    /**
     * 可选整数精确转换，拒绝悄悄截断小数和超出范围的值。
     *
     * @param value 待校验的精确数值；缺失值保持为空。
     * @return 当前操作计算或读取的数值。
     */
    private static Integer integer(BigDecimal value) {
        return value == null ? null : value.intValueExact();
    }
}
