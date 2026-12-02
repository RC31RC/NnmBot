package com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades;

import java.math.BigDecimal;
import java.util.List;

/**
 * 已采纳的紫卡兼容族。
 *
 * @param selected 本次已确认的具体武器
 * @param compatible 同族可装备该卡的武器
 * @param marketSlug 武器族的唯一 WM 裂罅拍卖标识
 * @param rivenType 已确认的紫卡类别
 * @param disposition 具体武器的官方倾向
 */
public record WarframeRivenFamilyDTO(WarframeRivenWeaponDTO selected, List<WarframeRivenWeaponDTO> compatible,
    String marketSlug, String rivenType, BigDecimal disposition) {
}
