package com.nnm.bot.warframe.persistent.official.mapper.equipment;

import static com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.OFFICIAL_SOURCE_CODE;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.equipment.WarframeEquipmentVO;
import java.util.*;
import org.springframework.stereotype.Component;
import static com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues.*;
import com.nnm.bot.warframe.persistent.official.pojo.dto.equipment.OfficialWarframeDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.equipment.OfficialWeaponDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.equipment.OfficialArchwingDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.equipment.OfficialAbilityDTO;
import com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues;

/** 将具体官方字段转换为OfficialEquipmentMapper展示结构，不读取字符串 JSON 路径。 */
@Component
public class OfficialEquipmentMapper {
    /**
     * 按实际输入类型选择编译期字段映射。
     *
     * @param warframeOfficialRecordRead 当前数据行。
     * @return 单个战甲或武器的展示条目。
     */
    public WarframeEquipmentVO.EntryVO map(WarframeOfficialRecordReadDTO warframeOfficialRecordRead) {
        return switch (warframeOfficialRecordRead.data()) {
            case OfficialWarframeDTO value -> map(warframeOfficialRecordRead, value);
            case OfficialWeaponDTO value -> map(warframeOfficialRecordRead, value);
            case OfficialArchwingDTO value -> map(warframeOfficialRecordRead, value);
            case OfficialAbilityDTO value -> map(warframeOfficialRecordRead, value);
            default -> null;
        };
    }

    /**
     * OfficialWarframeDTO 的具体字段映射。
     *
     * @param row 当前数据行。
     * @param officialWarframe 待处理的字段值。
     * @return 单个战甲或武器的展示条目。
     */
    private WarframeEquipmentVO.EntryVO map(WarframeOfficialRecordReadDTO row, OfficialWarframeDTO officialWarframe) {
        List<WarframeEquipmentVO.MetricVO> metrics = new ArrayList<>();
        if (officialWarframe.getHealth() != null)
            metrics.add(new WarframeEquipmentVO.MetricVO("生命", officialWarframe.getHealth()));
        if (officialWarframe.getShield() != null)
            metrics.add(new WarframeEquipmentVO.MetricVO("护盾", officialWarframe.getShield()));
        if (officialWarframe.getArmor() != null)
            metrics.add(new WarframeEquipmentVO.MetricVO("护甲", officialWarframe.getArmor()));
        if (officialWarframe.getPower() != null)
            metrics.add(new WarframeEquipmentVO.MetricVO("能量", officialWarframe.getPower()));
        if (officialWarframe.getSprintSpeed() != null)
            metrics.add(new WarframeEquipmentVO.MetricVO("冲刺", officialWarframe.getSprintSpeed()));
        if (officialWarframe.getMasteryReq() != null)
            metrics.add(new WarframeEquipmentVO.MetricVO("段位", officialWarframe.getMasteryReq()));
        List<WarframeEquipmentVO.AbilityVO> abilities = new ArrayList<>();
        int order = 1;
        for (OfficialWarframeDTO.AbilitiesDTO child : values(officialWarframe.getAbilities())) {
            abilities.add(new WarframeEquipmentVO.AbilityVO(order++,
                first(child.getAbilityUniqueName(), child.getUniqueName(), child.getRecordKey()),
                first(child.getAbilityNameZh(), child.getNameZh(), child.getNameEn(), child.getAbilityName(),
                    child.getName()),
                description(child), decimal(child.getEnergyRequiredToActivate()), first(child.getIcon()),
                first(child.getAbilityIconUrl(), child.getIconUrl()), OFFICIAL_SOURCE_CODE));
        }
        return new WarframeEquipmentVO.EntryVO(row.bkey(), name(row), description(officialWarframe),
            first(officialWarframe.getIcon()), first(officialWarframe.getIconUrl()), OFFICIAL_SOURCE_CODE,
            "ROOT_SELECTED", metrics, abilities);
    }

    /**
     * OfficialWeaponDTO 的具体字段映射。
     *
     * @param row 当前数据行。
     * @param officialWeapon 待处理的字段值。
     * @return 单个战甲或武器的展示条目。
     */
    private WarframeEquipmentVO.EntryVO map(WarframeOfficialRecordReadDTO row, OfficialWeaponDTO officialWeapon) {
        List<WarframeEquipmentVO.MetricVO> metrics = new ArrayList<>();
        if (officialWeapon.getMasteryReq() != null)
            metrics.add(new WarframeEquipmentVO.MetricVO("段位", officialWeapon.getMasteryReq()));
        if (officialWeapon.getTotalDamage() != null)
            metrics.add(new WarframeEquipmentVO.MetricVO("总伤害", officialWeapon.getTotalDamage()));
        List<WarframeEquipmentVO.AbilityVO> abilities = new ArrayList<>();
        return new WarframeEquipmentVO.EntryVO(row.bkey(), name(row), description(officialWeapon),
            first(officialWeapon.getIcon()), first(officialWeapon.getIconUrl()), OFFICIAL_SOURCE_CODE, "ROOT_SELECTED",
            metrics, abilities);
    }

    /**
     * OfficialArchwingDTO 的具体字段映射。
     *
     * @param row 当前数据行。
     * @param officialArchwing 待处理的字段值。
     * @return 单个战甲或武器的展示条目。
     */
    private WarframeEquipmentVO.EntryVO map(WarframeOfficialRecordReadDTO row, OfficialArchwingDTO officialArchwing) {
        List<WarframeEquipmentVO.MetricVO> metrics = new ArrayList<>();
        if (officialArchwing.getHealth() != null)
            metrics.add(new WarframeEquipmentVO.MetricVO("生命", officialArchwing.getHealth()));
        if (officialArchwing.getShield() != null)
            metrics.add(new WarframeEquipmentVO.MetricVO("护盾", officialArchwing.getShield()));
        if (officialArchwing.getArmor() != null)
            metrics.add(new WarframeEquipmentVO.MetricVO("护甲", officialArchwing.getArmor()));
        if (officialArchwing.getPower() != null)
            metrics.add(new WarframeEquipmentVO.MetricVO("能量", officialArchwing.getPower()));
        if (officialArchwing.getSprintSpeed() != null)
            metrics.add(new WarframeEquipmentVO.MetricVO("冲刺", officialArchwing.getSprintSpeed()));
        if (officialArchwing.getMasteryReq() != null)
            metrics.add(new WarframeEquipmentVO.MetricVO("段位", officialArchwing.getMasteryReq()));
        List<WarframeEquipmentVO.AbilityVO> abilities = new ArrayList<>();
        int order = 1;
        for (OfficialArchwingDTO.AbilitiesDTO child : values(officialArchwing.getAbilities())) {
            abilities.add(new WarframeEquipmentVO.AbilityVO(order++,
                first(child.getAbilityUniqueName(), child.getUniqueName(), child.getRecordKey()),
                first(child.getAbilityNameZh(), child.getNameZh(), child.getNameEn(), child.getAbilityName(),
                    child.getName()),
                description(child), decimal(child.getEnergyRequiredToActivate()), first(child.getIcon()),
                first(child.getAbilityIconUrl(), child.getIconUrl()), OFFICIAL_SOURCE_CODE));
        }
        return new WarframeEquipmentVO.EntryVO(row.bkey(), name(row), description(officialArchwing),
            first(officialArchwing.getIcon()), first(officialArchwing.getIconUrl()), OFFICIAL_SOURCE_CODE,
            "ROOT_SELECTED", metrics, abilities);
    }

    /**
     * OfficialAbilityDTO 的具体字段映射。
     *
     * @param row 当前数据行。
     * @param officialAbility 待处理的字段值。
     * @return 单个战甲或武器的展示条目。
     */
    private WarframeEquipmentVO.EntryVO map(WarframeOfficialRecordReadDTO row, OfficialAbilityDTO officialAbility) {
        List<WarframeEquipmentVO.MetricVO> metrics = new ArrayList<>();
        List<WarframeEquipmentVO.AbilityVO> abilities = new ArrayList<>();
        return new WarframeEquipmentVO.EntryVO(row.bkey(), name(row), description(officialAbility),
            first(officialAbility.getIcon()), first(officialAbility.getIconUrl()), OFFICIAL_SOURCE_CODE,
            "ROOT_SELECTED", metrics, abilities);
    }
}
