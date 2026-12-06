package com.nnm.bot.warframe.persistent.official.mapper.crafting;

import static com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.OFFICIAL_SOURCE_CODE;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.crafting.WarframeMaterialVO;
import java.util.*;
import org.springframework.stereotype.Component;
import static com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues.*;
import com.nnm.bot.warframe.persistent.official.pojo.dto.items.OfficialResourcesDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.equipment.OfficialGearDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.items.OfficialMiscDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.items.OfficialCustomsDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.equipment.OfficialAnimalDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.equipment.OfficialDronesDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.items.OfficialFusionBundlesDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.items.OfficialBoosterDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.items.OfficialCreditBundleDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.items.OfficialBundleDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.items.OfficialRewardPackDTO;
import com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues;

/** 将具体官方字段转换为OfficialMaterialMapper展示结构，不读取字符串 JSON 路径。 */
@Component
public class OfficialMaterialMapper {
    /**
     * 按实际输入类型选择编译期字段映射。
     *
     * @param warframeOfficialRecordRead 当前数据行。
     * @return 单个材料或资源的展示条目。
     */
    public WarframeMaterialVO.EntryVO map(WarframeOfficialRecordReadDTO warframeOfficialRecordRead) {
        return switch (warframeOfficialRecordRead.data()) {
            case OfficialResourcesDTO value -> map(warframeOfficialRecordRead, value);
            case OfficialGearDTO value -> map(warframeOfficialRecordRead, value);
            case OfficialMiscDTO value -> map(warframeOfficialRecordRead, value);
            case OfficialCustomsDTO value -> map(warframeOfficialRecordRead, value);
            case OfficialAnimalDTO value -> map(warframeOfficialRecordRead, value);
            case OfficialDronesDTO value -> map(warframeOfficialRecordRead, value);
            case OfficialFusionBundlesDTO value -> map(warframeOfficialRecordRead, value);
            case OfficialBoosterDTO value -> map(warframeOfficialRecordRead, value);
            case OfficialCreditBundleDTO value -> map(warframeOfficialRecordRead, value);
            case OfficialBundleDTO value -> map(warframeOfficialRecordRead, value);
            case OfficialRewardPackDTO value -> map(warframeOfficialRecordRead, value);
            default -> null;
        };
    }

    /**
     * OfficialResourcesDTO 的具体字段映射。
     *
     * @param row 当前数据行。
     * @param officialResources 待处理的字段值。
     * @return 单个材料或资源的展示条目。
     */
    private WarframeMaterialVO.EntryVO map(WarframeOfficialRecordReadDTO row, OfficialResourcesDTO officialResources) {
        List<WarframeMaterialVO.AttributeVO> attributes = new ArrayList<>();
        if (officialResources.getRarity() != null)
            attributes.add(new WarframeMaterialVO.AttributeVO("稀有度", first(officialResources.getRarity())));
        return new WarframeMaterialVO.EntryVO(row.bkey(), name(row), description(officialResources),
            first(officialResources.getProductCategory()), null, first(officialResources.getIcon()),
            first(officialResources.getIconUrl()), OFFICIAL_SOURCE_CODE, "ROOT_SELECTED", null, attributes);
    }

    /**
     * OfficialGearDTO 的具体字段映射。
     *
     * @param row 当前数据行。
     * @param officialGear 待处理的字段值。
     * @return 单个材料或资源的展示条目。
     */
    private WarframeMaterialVO.EntryVO map(WarframeOfficialRecordReadDTO row, OfficialGearDTO officialGear) {
        List<WarframeMaterialVO.AttributeVO> attributes = new ArrayList<>();
        return new WarframeMaterialVO.EntryVO(row.bkey(), name(row), description(officialGear), "", null,
            first(officialGear.getIcon()), first(officialGear.getIconUrl()), OFFICIAL_SOURCE_CODE, "ROOT_SELECTED",
            null, attributes);
    }

    /**
     * OfficialMiscDTO 的具体字段映射。
     *
     * @param row 当前数据行。
     * @param officialMisc 待处理的字段值。
     * @return 单个材料或资源的展示条目。
     */
    private WarframeMaterialVO.EntryVO map(WarframeOfficialRecordReadDTO row, OfficialMiscDTO officialMisc) {
        List<WarframeMaterialVO.AttributeVO> attributes = new ArrayList<>();
        if (officialMisc.getRarity() != null)
            attributes.add(new WarframeMaterialVO.AttributeVO("稀有度", first(officialMisc.getRarity())));
        return new WarframeMaterialVO.EntryVO(row.bkey(), name(row), description(officialMisc),
            first(officialMisc.getProductCategory()), null, first(officialMisc.getIcon()),
            first(officialMisc.getIconUrl()), OFFICIAL_SOURCE_CODE, "ROOT_SELECTED", null, attributes);
    }

    /**
     * OfficialCustomsDTO 的具体字段映射。
     *
     * @param row 当前数据行。
     * @param officialCustoms 待处理的字段值。
     * @return 单个材料或资源的展示条目。
     */
    private WarframeMaterialVO.EntryVO map(WarframeOfficialRecordReadDTO row, OfficialCustomsDTO officialCustoms) {
        List<WarframeMaterialVO.AttributeVO> attributes = new ArrayList<>();
        return new WarframeMaterialVO.EntryVO(row.bkey(), name(row), description(officialCustoms), "", null,
            first(officialCustoms.getIcon()), first(officialCustoms.getIconUrl()), OFFICIAL_SOURCE_CODE,
            "ROOT_SELECTED", null, attributes);
    }

    /**
     * OfficialAnimalDTO 的具体字段映射。
     *
     * @param row 当前数据行。
     * @param officialAnimal 待处理的字段值。
     * @return 单个材料或资源的展示条目。
     */
    private WarframeMaterialVO.EntryVO map(WarframeOfficialRecordReadDTO row, OfficialAnimalDTO officialAnimal) {
        List<WarframeMaterialVO.AttributeVO> attributes = new ArrayList<>();
        return new WarframeMaterialVO.EntryVO(row.bkey(), name(row), description(officialAnimal), "", null,
            first(officialAnimal.getIcon()), first(officialAnimal.getIconUrl()), OFFICIAL_SOURCE_CODE, "ROOT_SELECTED",
            null, attributes);
    }

    /**
     * OfficialDronesDTO 的具体字段映射。
     *
     * @param row 当前数据行。
     * @param officialDrones 待处理的字段值。
     * @return 单个材料或资源的展示条目。
     */
    private WarframeMaterialVO.EntryVO map(WarframeOfficialRecordReadDTO row, OfficialDronesDTO officialDrones) {
        List<WarframeMaterialVO.AttributeVO> attributes = new ArrayList<>();
        if (officialDrones.getBinCount() != null)
            attributes.add(new WarframeMaterialVO.AttributeVO("数量", first(officialDrones.getBinCount())));
        return new WarframeMaterialVO.EntryVO(row.bkey(), name(row), description(officialDrones), "", null,
            first(officialDrones.getIcon()), first(officialDrones.getIconUrl()), OFFICIAL_SOURCE_CODE, "ROOT_SELECTED",
            null, attributes);
    }

    /**
     * OfficialFusionBundlesDTO 的具体字段映射。
     *
     * @param row 当前数据行。
     * @param officialFusionBundles 待处理的字段值。
     * @return 单个材料或资源的展示条目。
     */
    private WarframeMaterialVO.EntryVO map(WarframeOfficialRecordReadDTO row,
        OfficialFusionBundlesDTO officialFusionBundles) {
        List<WarframeMaterialVO.AttributeVO> attributes = new ArrayList<>();
        return new WarframeMaterialVO.EntryVO(row.bkey(), name(row), description(officialFusionBundles), "", null,
            first(officialFusionBundles.getIcon()), first(officialFusionBundles.getIconUrl()), OFFICIAL_SOURCE_CODE,
            "ROOT_SELECTED", null, attributes);
    }

    /**
     * OfficialBoosterDTO 的具体字段映射。
     *
     * @param row 当前数据行。
     * @param officialBooster 待处理的字段值。
     * @return 单个材料或资源的展示条目。
     */
    private WarframeMaterialVO.EntryVO map(WarframeOfficialRecordReadDTO row, OfficialBoosterDTO officialBooster) {
        List<WarframeMaterialVO.AttributeVO> attributes = new ArrayList<>();
        return new WarframeMaterialVO.EntryVO(row.bkey(), name(row), description(officialBooster), "", null,
            first(officialBooster.getIcon()), "", OFFICIAL_SOURCE_CODE, "ROOT_SELECTED", null, attributes);
    }

    /**
     * OfficialCreditBundleDTO 的具体字段映射。
     *
     * @param row 当前数据行。
     * @param officialCreditBundle 待处理的字段值。
     * @return 单个材料或资源的展示条目。
     */
    private WarframeMaterialVO.EntryVO map(WarframeOfficialRecordReadDTO row,
        OfficialCreditBundleDTO officialCreditBundle) {
        List<WarframeMaterialVO.AttributeVO> attributes = new ArrayList<>();
        return new WarframeMaterialVO.EntryVO(row.bkey(), name(row), description(officialCreditBundle), "", null,
            first(officialCreditBundle.getIcon()), "", OFFICIAL_SOURCE_CODE, "ROOT_SELECTED", null, attributes);
    }

    /**
     * OfficialBundleDTO 的具体字段映射。
     *
     * @param row 当前数据行。
     * @param officialBundle 待处理的字段值。
     * @return 单个材料或资源的展示条目。
     */
    private WarframeMaterialVO.EntryVO map(WarframeOfficialRecordReadDTO row, OfficialBundleDTO officialBundle) {
        List<WarframeMaterialVO.AttributeVO> attributes = new ArrayList<>();
        return new WarframeMaterialVO.EntryVO(row.bkey(), name(row), description(officialBundle), "", null,
            first(officialBundle.getIcon()), first(officialBundle.getIconUrl()), OFFICIAL_SOURCE_CODE, "ROOT_SELECTED",
            null, attributes);
    }

    /**
     * OfficialRewardPackDTO 的具体字段映射。
     *
     * @param row 当前数据行。
     * @param officialRewardPack 待处理的字段值。
     * @return 单个材料或资源的展示条目。
     */
    private WarframeMaterialVO.EntryVO map(WarframeOfficialRecordReadDTO row,
        OfficialRewardPackDTO officialRewardPack) {
        List<WarframeMaterialVO.AttributeVO> attributes = new ArrayList<>();
        return new WarframeMaterialVO.EntryVO(row.bkey(), name(row), description(officialRewardPack), "", null,
            first(officialRewardPack.getIcon()), first(officialRewardPack.getIconUrl()), OFFICIAL_SOURCE_CODE,
            "ROOT_SELECTED", null, attributes);
    }
}
