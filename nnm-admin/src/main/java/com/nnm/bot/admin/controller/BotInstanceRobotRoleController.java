package com.nnm.bot.admin.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.nnm.bot.admin.pojo.dto.bot.role.BotInstanceRobotRoleSaveDTO;
import com.nnm.bot.admin.service.bot.role.BotRobotRoleManagementService;
import com.nnm.bot.common.response.ApiResponse;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** 以机器人实例为主体维护能力角色绑定。 */
@RestController
@RequestMapping("/api/admin/bot-instances")
public class BotInstanceRobotRoleController {

    @Resource
    private BotRobotRoleManagementService botRobotRoleManagementService;

    /**
     * 分配机器人角色集合。
     *
     * @param id 目标机器人实例机器人角色的标识
     * @param request 业务输入中的机器人实例机器人角色保存
     * @return 本次操作的响应状态
     */
    @PostMapping("/{id}/robot-roles/update")
    @SaCheckPermission("bot:command:update")
    public ApiResponse<Void> assignRobotRoles(@PathVariable long id,
        @Valid @RequestBody BotInstanceRobotRoleSaveDTO request) {
        botRobotRoleManagementService.assignInstanceRoles(id, request.roleIds());
        return ApiResponse.ok();
    }
}
