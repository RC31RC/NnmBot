package com.nnm.bot.warframe.runtime.service.vendor;

import com.nnm.bot.warframe.runtime.pojo.dto.vendor.AcrithisSelectionDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.AcrithisVO;
import com.nnm.bot.warframe.runtime.pojo.dto.vendor.WarframeVendorObservationDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.WarframeWeaponVendorVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateCommandVO;

/** 使用官方 Vendor 资料计算商人轮换并管理本轮人工确认。 */
public interface WarframeVendorRotationService {
    /**
     * 优先投影当前官方快照的钢铁周奖励。快照缺项时使用已采纳 Vendor 的商品序列和周次起点。
     *
     * @param state 当前动态快照
     * @return 当前奖励及固定商品，资料不足时返回可确认的候选
     */
    WarframeWorldStateCommandVO steelPath(WorldStateDTO state);

    /** 查询言录使本周商品，人工结果优先。 */
    AcrithisVO acrithis();

    /** 保存本周商品，空列表恢复自动采集。 */
    AcrithisVO confirmAcrithis(AcrithisSelectionDTO selection);

    /** @return 当前四日轮换预测与本机人工填报 */
    WarframeWeaponVendorVO weapons();

    /**
     * @param observation 商人、轮次、武器及选填属性。
     * @return 更新后的轮换展示。
     */
    WarframeWeaponVendorVO observe(WarframeVendorObservationDTO observation);
}
