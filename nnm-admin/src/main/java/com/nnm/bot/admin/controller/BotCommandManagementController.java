package com.nnm.bot.admin.controller;

import com.nnm.bot.admin.pojo.vo.bot.command.BotCommandVO;
import com.nnm.bot.admin.pojo.vo.bot.command.BotCommandRoleVO;
import com.nnm.bot.admin.pojo.vo.bot.command.BotCommandCostVO;
import com.nnm.bot.admin.controller.assembler.bot.AdminBotCommandViewAssembler;
import cn.dev33.satoken.annotation.SaCheckPermission;
import com.nnm.bot.admin.pojo.dto.bot.command.BotCommandDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotCommandCostDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotCommandCostSaveDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotCommandRoleDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotCommandRoleSaveDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotCommandSaveDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotCommandSystemRoleSaveDTO;
import com.nnm.bot.admin.service.bot.command.BotCommandManagementService;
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

/** 管理机器人命令定义、权限及执行配置。 */
@RestController
@RequestMapping("/api/admin/bot-commands")
public class BotCommandManagementController {

    @Resource
    private BotCommandManagementService botCommandManagementService;

    /**
     * 提供可供展示或选择的命令。
     *
     * @param ignored 框架回调要求传入的参数
     * @return 可供展示或选择的命令
     */
    @PostMapping("/query")
    @SaCheckPermission("bot:command:view")
    public ApiResponse<List<BotCommandVO>> commands(@RequestBody(required = false) EmptyDTO ignored) {
        return ApiResponse.ok(AdminBotCommandViewAssembler.toBotCommandVO(botCommandManagementService.commands()));
    }

    /**
     * 更新机器人命令管理。
     *
     * @param code 目标机器人命令管理的编码
     * @param request 业务输入中的机器人命令保存
     * @return 本次操作的响应状态
     */
    @PostMapping("/{code}/update")
    @SaCheckPermission("bot:command:update")
    public ApiResponse<Void> update(@PathVariable String code, @Valid @RequestBody BotCommandSaveDTO request) {
        botCommandManagementService.update(code, request);
        return ApiResponse.ok();
    }

    /**
     * 提供匹配到的角色。
     *
     * @param code 目标机器人命令管理的编码
     * @param ignored 框架回调要求传入的参数
     * @return 匹配到的角色
     */
    @PostMapping("/{code}/robot-roles/query")
    @SaCheckPermission("bot:command:view")
    public ApiResponse<List<BotCommandRoleVO>> roles(@PathVariable String code,
        @RequestBody(required = false) EmptyDTO ignored) {
        return ApiResponse.ok(AdminBotCommandViewAssembler.toBotCommandRoleVO(botCommandManagementService.roles(code)));
    }

    /**
     * 更新角色集合。
     *
     * @param code 目标机器人命令管理的编码
     * @param request 业务输入中的机器人命令角色保存
     * @return 本次操作的响应状态
     */
    @PostMapping("/{code}/robot-roles/update")
    @SaCheckPermission("bot:command:update")
    public ApiResponse<Void> updateRoles(@PathVariable String code, @Valid @RequestBody BotCommandRoleSaveDTO request) {
        botCommandManagementService.updateRoles(code, request);
        return ApiResponse.ok();
    }

    /**
     * 返回系统角色标识集合。
     *
     * @param code 目标机器人命令管理的编码
     * @param ignored 框架回调要求传入的参数
     * @return 包含业务结果的响应
     */
    @PostMapping("/{code}/system-role-ids/query")
    @SaCheckPermission("bot:command:view")
    public ApiResponse<List<Long>> systemRoleIds(@PathVariable String code,
        @RequestBody(required = false) EmptyDTO ignored) {
        // 角色详情复用系统管理的 /roles；这里仅返回命令已绑定的主键。
        return ApiResponse.ok(botCommandManagementService.systemRoleIds(code));
    }

    /**
     * 更新系统角色。
     *
     * @param code 目标机器人命令管理的编码
     * @param request 业务输入中的机器人命令系统角色保存
     * @return 本次操作的响应状态
     */
    @PostMapping("/{code}/system-roles/update")
    @SaCheckPermission("bot:command:update")
    public ApiResponse<Void> updateSystemRoles(@PathVariable String code,
        @Valid @RequestBody BotCommandSystemRoleSaveDTO request) {
        botCommandManagementService.updateSystemRoles(code, request);
        return ApiResponse.ok();
    }

    /**
     * 返回消耗积分。
     *
     * @param code 目标机器人命令管理的编码
     * @param ignored 框架回调要求传入的参数
     * @return 包含机器人命令消耗积分VO的响应
     */
    @PostMapping("/{code}/cost/query")
    @SaCheckPermission("bot:command:view")
    public ApiResponse<BotCommandCostVO> cost(@PathVariable String code,
        @RequestBody(required = false) EmptyDTO ignored) {
        return ApiResponse.ok(AdminBotCommandViewAssembler.toBotCommandCostVO(botCommandManagementService.cost(code)));
    }

    /**
     * 更新消耗积分。
     *
     * @param code 目标机器人命令管理的编码
     * @param request 业务输入中的机器人命令消耗积分保存
     * @return 本次操作的响应状态
     */
    @PostMapping("/{code}/cost/update")
    @SaCheckPermission("bot:command:update")
    public ApiResponse<Void> updateCost(@PathVariable String code, @Valid @RequestBody BotCommandCostSaveDTO request) {
        botCommandManagementService.updateCost(code, request);
        return ApiResponse.ok();
    }
}
