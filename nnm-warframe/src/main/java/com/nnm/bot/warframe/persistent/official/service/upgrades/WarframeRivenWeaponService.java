package com.nnm.bot.warframe.persistent.official.service.upgrades;

import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenWeaponDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenFamilyDTO;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface WarframeRivenWeaponService {
    /**
     * 按规范化武器名称建立紫卡武器索引，保留重名候选。
     *
     * @return 以本方法约定的业务键组织的数据映射。
     */
    Map<String, WarframeRivenWeaponDTO> index();

    /**
     * 以已采纳的紫卡武器名称或路径确认卡面武器。
     *
     * @param header 去除紫卡词缀后的名称
     * @return 全部精确身份，重名时由调用方保留歧义
     */
    List<WarframeRivenWeaponDTO> exactNames(String header);

    /**
     * 只在紫卡武器名称中为疑似 OCR 错字提供候选。
     *
     * @param headers 卡名所在的候选片段
     * @return 少量名称相近的候选，供人工区分
     */
    List<String> ocrCandidates(List<String> headers);

    /** 返回卡名中间漏一字或错读一个同音汉字的官方候选，供卡面证据进一步核对。 */
    List<WarframeRivenWeaponDTO> titleCorrectionCandidates(String header);

    /**
     * 由已确认的官方装备路径查询紫卡适用武器及唯一市场身份。
     *
     * @param weaponKey 完整官方武器路径
     * @return 已确认的武器族；路径未登记时为空
     */
    Optional<WarframeRivenFamilyDTO> family(String weaponKey);

    /** @return 已采纳武器与各自所属的紫卡兼容族，用于批量刷新。 */
    List<WarframeRivenFamilyDTO> families();

    /**
     * @param family 已确认的紫卡兼容族
     * @return WM 全族共用的参考变体，优先 Prime，不随本次查询的变体改变。
     */
    Optional<WarframeRivenWeaponDTO> recommendationVariant(WarframeRivenFamilyDTO family);

    /** @return WFSim 查询目标，指定进阶版优先，普通版取家族代表。 */
    String dpsRepresentativeName(WarframeRivenFamilyDTO family);

    /**
     * 批量确认适用的资料变体，同一批复用官方装备查询。
     *
     * @param families 当前武器族清单
     * @return 以 WM 家族标识索引统一的参考变体
     */
    Map<String, WarframeRivenWeaponDTO> recommendationVariants(List<WarframeRivenFamilyDTO> families);
}
