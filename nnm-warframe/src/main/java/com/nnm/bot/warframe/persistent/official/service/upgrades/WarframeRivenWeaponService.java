package com.nnm.bot.warframe.persistent.official.service.upgrades;

import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenWeaponDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenFamilyDTO;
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
     * 由已确认的官方装备路径查询紫卡适用武器及唯一市场身份。
     *
     * @param weaponKey 完整官方武器路径
     * @return 已确认的武器族；路径未登记时为空
     */
    Optional<WarframeRivenFamilyDTO> family(String weaponKey);
}
