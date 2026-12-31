package com.nnm.bot.warframe.runtime.service.vendor;

import com.nnm.bot.warframe.runtime.constant.WeeklyShopSource;
import com.nnm.bot.warframe.runtime.constant.WikiRefreshStatus;
import com.nnm.bot.warframe.runtime.ocr.WarframeRotationScreenshot;
import com.nnm.bot.warframe.runtime.pojo.dto.vendor.AcrithisSelectionDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.vendor.WeeklyVendorPriceDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.vendor.WarframeVendorObservationDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.RotationProposalDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.AcrithisVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.NatahgasaCardVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.WarframeWeaponVendorVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateCommandVO;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiSnapshotRawData.Ware;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiSnapshotRawData.Wares;
import java.math.BigDecimal;
import java.util.List;

/** 使用官方 Vendor 资料计算商人轮换并管理本轮人工确认。 */
public interface WarframeVendorRotationService {
    /**
     * 优先投影当前官方快照的钢铁周奖励。快照缺项时使用已采纳 Vendor 的商品序列和周次起点。
     *
     * @param state 当前动态快照
     * @return 当前奖励及固定商品，资料不足时返回可确认的候选
     */
    WarframeWorldStateCommandVO steelPath(WorldStateDTO state);

    /** 查询有效期内的娜塔喀萨商品与所需材料，未上报时返回空清单。 */
    NatahgasaCardVO natahgasa();

    /** 将本周已知清单中的中英文名和受管别名规范为官方名称。 */
    RotationProposalDTO<Wares> prepareNatahgasa(String monday, List<Ware> offers);

    /** 再次核对轮次及目录，只合并缺失字段。 */
    void confirmMissingNatahgasa(Wares wares, WeeklyShopSource origin);

    /** 查询言录使本周商品，人工结果优先。 */
    AcrithisVO acrithis();

    /** 调整本周已知的言录使轮换材料数量，不改变人工选品。 */
    AcrithisVO changeAcrithisPrice(WeeklyVendorPriceDTO price);

    /** 调整本周已上报的娜塔喀萨材料数量，撤销后重新使用来源报价。 */
    NatahgasaCardVO changeNatahgasaPrice(WeeklyVendorPriceDTO price);

    /** 保存本周商品，空列表恢复自动采集。 */
    AcrithisVO confirmAcrithis(AcrithisSelectionDTO selection);

    /** @return 当前四日轮换预测与本机人工填报 */
    WarframeWeaponVendorVO weapons();

    /**
     * @param observation 商人、轮次、武器及选填属性。
     * @return 更新后的轮换展示。
     */
    WarframeWeaponVendorVO observe(WarframeVendorObservationDTO observation);

    /** 只检查共用的已发布轮换版本，不代表单个商人的数据有变化。 */
    WikiRefreshStatus refreshPublishedRotation();

    /** 将用户给出的本周商品名匹配到唯一选项，预览新增项。 */
    RotationProposalDTO<AcrithisSelectionDTO> prepareAcrithis(List<String> names);

    /** 从同一份周商品目录中匹配截图并核对数量。 */
    RotationProposalDTO<AcrithisSelectionDTO> prepareAcrithisFromScreenshot(WarframeRotationScreenshot screenshot);

    /** 复核到期时刻、候选及本周限额，拒绝覆盖已有人工确认。 */
    void confirmMissingAcrithis(AcrithisSelectionDTO selection, WeeklyShopSource origin);

    /** 从当前有效商人的在售武器唯一确定武器、轮次和允许的元素。 */
    RotationProposalDTO<WarframeVendorObservationDTO> prepareObservation(String weapon, String element,
        BigDecimal percent);

    /** 只接受单把在售武器、单个元素和单个加成。 */
    RotationProposalDTO<WarframeVendorObservationDTO>
        prepareObservationFromScreenshot(WarframeRotationScreenshot screenshot);

    /** 复用后台校验并条件写入，不允许清空。 */
    void confirmMissingObservation(WarframeVendorObservationDTO observation);
}
