package com.nnm.bot.admin.controller;

import com.nnm.bot.admin.pojo.vo.bot.role.BotRobotRoleVO;
import com.nnm.bot.admin.controller.assembler.bot.AdminBotRoleViewAssembler;
import cn.dev33.satoken.annotation.SaCheckPermission;
import com.nnm.bot.admin.pojo.dto.bot.role.BotRobotRoleDTO;
import com.nnm.bot.admin.pojo.dto.bot.role.BotRobotRoleSaveDTO;
import com.nnm.bot.admin.service.bot.role.BotRobotRoleManagementService;
import com.nnm.bot.common.response.ApiResponse;
import com.nnm.bot.common.web.EmptyDTO;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 管理机器人能力角色及其命令授权。 */
@RestController
@RequestMapping("/api/admin/bot-robot-roles")
public class BotRobotRoleManagementController {

    @Resource
    private BotRobotRoleManagementService botRobotRoleManagementService;

    /**
     * list机器人能力角色管理。
     *
     * @param ignored 框架回调要求传入的参数
     * @return 包含业务结果的响应
     */
    @PostMapping("/query")
    @SaCheckPermission("bot:command:view")
    public ApiResponse<List<BotRobotRoleVO>> list(@RequestBody(required = false) EmptyDTO ignored) {
        return ApiResponse.ok(AdminBotRoleViewAssembler.toBotRobotRoleVO(botRobotRoleManagementService.list()));
    }

    /**
     * 创建机器人能力角色管理。
     *
     * @param request 业务输入中的机器人能力角色保存
     * @return 包含长整数的响应
     */
    @PostMapping
    @SaCheckPermission("bot:command:update")
    public ApiResponse<Long> create(@Valid @RequestBody BotRobotRoleSaveDTO request) {
        return ApiResponse.ok(botRobotRoleManagementService.create(request));
    }

    /**
     * 更新机器人能力角色管理。
     *
     * @param id 目标机器人能力角色管理的标识
     * @param request 业务输入中的机器人能力角色保存
     * @return 本次操作的响应状态
     */
    @PostMapping("/{id}/update")
    @SaCheckPermission("bot:command:update")
    public ApiResponse<Void> update(@PathVariable long id, @Valid @RequestBody BotRobotRoleSaveDTO request) {
        botRobotRoleManagementService.update(id, request);
        return ApiResponse.ok();
    }

    /**
     * 删除机器人能力角色管理。
     *
     * @param id 目标机器人能力角色管理的标识
     * @return 本次操作的响应状态
     */
    @PostMapping("/{id}/delete")
    @SaCheckPermission("bot:command:update")
    public ApiResponse<Void> delete(@PathVariable long id) {
        botRobotRoleManagementService.delete(id);
        return ApiResponse.ok();
    }
}
