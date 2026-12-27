package com.nnm.bot.admin.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.nnm.bot.admin.pojo.vo.bot.fencing.FencingItemVO;
import com.nnm.bot.common.response.ApiResponse;
import com.nnm.bot.core.group.pojo.dto.FencingItemDTO;
import com.nnm.bot.core.group.service.FencingService;
import jakarta.annotation.Resource;
import java.util.List;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 击剑道具配置，不对外暴露玩家关系。 */
@RestController
@RequestMapping("/api/admin/bot-fencing")
public class BotFencingController {
    /** 游戏逻辑与商店共用一份配置。 */
    @Resource
    private FencingService fencingService;

    /** 读取全部道具及上架状态。 */
    @PostMapping("/query")
    @SaCheckPermission("bot:fencing:view")
    public ApiResponse<List<FencingItemVO>> items() {
        return ApiResponse.ok(fencingService.items().stream().map(FencingItemVO::from).toList());
    }

    /** 创建或调整一个道具。 */
    @PostMapping("/save")
    @SaCheckPermission("bot:fencing:update")
    public ApiResponse<FencingItemVO> save(@RequestBody FencingItemDTO item) {
        return ApiResponse.ok(FencingItemVO.from(fencingService.save(item)));
    }
}
