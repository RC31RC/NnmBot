package com.nnm.bot.warframe.controller.runtime;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.nnm.bot.common.response.ApiResponse;
import com.nnm.bot.warframe.constant.WarframePermissions;
import com.nnm.bot.warframe.runtime.pojo.dto.vendor.WarframeVendorObservationDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.WarframeWeaponVendorVO;
import com.nnm.bot.warframe.runtime.service.vendor.WarframeVendorRotationService;
import com.nnm.bot.warframe.runtime.pojo.dto.vendor.AcrithisSelectionDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.vendor.WeeklyVendorPriceDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.AcrithisVO;
import com.nnm.bot.warframe.runtime.pojo.vo.vendor.NatahgasaCardVO;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 轮换商人当前商品与人工确认的管理接口。 */
@RestController
@RequestMapping("/api/admin/warframe/runtime/weapon-vendors")
public class WarframeWeaponVendorController {
    /** 复用命令与大学习的商人数据，查询不触发采集。 */
    @Resource
    private WarframeVendorRotationService warframeVendorRotationService;

    /** 查询言录使本周选项和已知商品。 */
    @PostMapping("/acrithis")
    @SaCheckPermission("warframe:world:view")
    public ApiResponse<AcrithisVO> acrithis() {
        return ApiResponse.ok(warframeVendorRotationService.acrithis());
    }

    /** 查询娜塔喀萨当周已知商品、每份数量和兑换材料。 */
    @PostMapping("/natahgasa")
    @SaCheckPermission("warframe:world:view")
    public ApiResponse<NatahgasaCardVO> natahgasa() {
        return ApiResponse.ok(warframeVendorRotationService.natahgasa());
    }

    /** 修正言录使已知轮换材料的每份数量。 */
    @PostMapping("/acrithis/price")
    @SaCheckPermission(WarframePermissions.WORLD_REFRESH)
    public ApiResponse<AcrithisVO> changeAcrithisPrice(@RequestBody WeeklyVendorPriceDTO price) {
        return ApiResponse.ok(warframeVendorRotationService.changeAcrithisPrice(price));
    }

    /** 修正娜塔喀萨已上报的单个材料数量。 */
    @PostMapping("/natahgasa/price")
    @SaCheckPermission(WarframePermissions.WORLD_REFRESH)
    public ApiResponse<NatahgasaCardVO> changeNatahgasaPrice(@RequestBody WeeklyVendorPriceDTO price) {
        return ApiResponse.ok(warframeVendorRotationService.changeNatahgasaPrice(price));
    }

    /** 保存或撤销人工商品。 */
    @PostMapping("/acrithis/selection")
    @SaCheckPermission(WarframePermissions.WORLD_REFRESH)
    public ApiResponse<AcrithisVO> confirmAcrithis(@RequestBody AcrithisSelectionDTO selection) {
        return ApiResponse.ok(warframeVendorRotationService.confirmAcrithis(selection));
    }

    /** @return 当前四日轮换及确认的属性。 */
    @PostMapping("/query")
    @SaCheckPermission("warframe:world:view")
    public ApiResponse<WarframeWeaponVendorVO> query() {
        return ApiResponse.ok(warframeVendorRotationService.weapons());
    }

    /**
     * @param observation 当前轮次武器的元素与数值。
     * @return 保存后的当前轮换。
     */
    @PostMapping("/observation")
    @SaCheckPermission(WarframePermissions.WORLD_REFRESH)
    public ApiResponse<WarframeWeaponVendorVO> observe(@RequestBody WarframeVendorObservationDTO observation) {
        return ApiResponse.ok(warframeVendorRotationService.observe(observation));
    }
}
