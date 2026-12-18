package com.nnm.bot.warframe.controller.persistent.curated;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.nnm.bot.common.response.ApiResponse;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeCircuitRotationTrack;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.worldstate.WarframeCircuitWeekDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.worldstate.WarframeCircuitWeekVO;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.worldstate.WarframeCircuitWeekVO.ChoiceVO;
import com.nnm.bot.warframe.persistent.curated.service.worldstate.WarframeCircuitRotationService;
import jakarta.annotation.Resource;
import java.util.List;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 社区数据中的回廊时间线及每周候选管理。 */
@RestController
@RequestMapping("/api/admin/warframe/community/circuit-rotation")
public class WarframeCircuitRotationController {
    /** 管理周配置及官方候选校验。 */
    @Resource
    private WarframeCircuitRotationService warframeCircuitRotationService;

    /** @return 两条轨道的完整社区轮换。 */
    @PostMapping
    @SaCheckPermission("warframe:community:view")
    public ApiResponse<List<WarframeCircuitWeekVO>> timeline() {
        return ApiResponse.ok(warframeCircuitRotationService.timeline());
    }

    /** @return 用于编辑候选的官方名称选项。 */
    @PostMapping("/choices")
    @SaCheckPermission("warframe:community:view")
    public ApiResponse<List<ChoiceVO>> choices(
        @RequestParam
        WarframeCircuitRotationTrack track,
        @RequestParam(defaultValue = "")
        String keyword) {
        return ApiResponse.ok(warframeCircuitRotationService.choices(track, keyword));
    }

    /** 保存一周的候选和顺序。 */
    @PostMapping("/weeks")
    @SaCheckPermission("warframe:community:update")
    public ApiResponse<Void> save(
        @RequestBody
        WarframeCircuitWeekDTO input) {
        warframeCircuitRotationService.save(input);
        return ApiResponse.ok();
    }
}
