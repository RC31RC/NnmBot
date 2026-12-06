package com.nnm.bot.admin.controller;

import com.nnm.bot.admin.pojo.vo.bot.scope.BotScopeVO;
import com.nnm.bot.admin.pojo.vo.bot.scope.BotScopeMemberVO;
import com.nnm.bot.admin.pojo.vo.bot.scope.BotScopeDiscoveryVO;
import com.nnm.bot.admin.controller.assembler.bot.AdminBotScopeViewAssembler;
import cn.dev33.satoken.annotation.SaCheckPermission;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeDTO;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeMemberDTO;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeMemberUpdateDTO;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeCreateDTO;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeUpdateDTO;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeDiscoveryDTO;
import com.nnm.bot.admin.service.bot.scope.BotScopeManagementService;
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

/** 管理机器人作用域、成员同步及平台发现结果。 */
@RestController
@RequestMapping("/api/admin/bot-scopes")
public class BotScopeManagementController {

    @Resource
    private BotScopeManagementService botScopeManagementService;

    /**
     * 返回作用域。
     *
     * @param ignored 框架回调要求传入的参数
     * @return 包含业务结果的响应
     */
    @PostMapping("/query")
    @SaCheckPermission("bot:group:view")
    public ApiResponse<List<BotScopeVO>> scopes(@RequestBody(required = false) EmptyDTO ignored) {
        return ApiResponse.ok(AdminBotScopeViewAssembler.toBotScopeVO(botScopeManagementService.scopes()));
    }

    /**
     * 返回发现。
     *
     * @param ignored 框架回调要求传入的参数
     * @return 包含业务结果的响应
     */
    @PostMapping("/discovery/query")
    @SaCheckPermission("bot:group:view")
    public ApiResponse<List<BotScopeDiscoveryVO>> discovery(@RequestBody(required = false) EmptyDTO ignored) {
        return ApiResponse.ok(AdminBotScopeViewAssembler.toBotScopeDiscoveryVO(botScopeManagementService.discover()));
    }

    /**
     * 创建机器人作用域管理。
     *
     * @param request 业务输入中的机器人作用域创建
     * @return 包含长整数的响应
     */
    @PostMapping
    @SaCheckPermission("bot:group:update")
    public ApiResponse<Long> create(@Valid @RequestBody BotScopeCreateDTO request) {
        return ApiResponse.ok(botScopeManagementService.create(request));
    }

    /**
     * 更新机器人作用域管理。
     *
     * @param id 目标机器人作用域管理的标识
     * @param request 业务输入中的机器人作用域更新
     * @return 本次操作的响应状态
     */
    @PostMapping("/{id}/update")
    @SaCheckPermission("bot:group:update")
    public ApiResponse<Void> update(@PathVariable long id, @Valid @RequestBody BotScopeUpdateDTO request) {
        botScopeManagementService.update(id, request);
        return ApiResponse.ok();
    }

    /**
     * 删除机器人作用域管理。
     *
     * @param id 目标机器人作用域管理的标识
     * @return 本次操作的响应状态
     */
    @PostMapping("/{id}/delete")
    @SaCheckPermission("bot:group:delete")
    public ApiResponse<Void> delete(@PathVariable long id) {
        botScopeManagementService.delete(id);
        return ApiResponse.ok();
    }

    /**
     * 返回成员集合。
     *
     * @param id 目标机器人作用域管理的标识
     * @param ignored 框架回调要求传入的参数
     * @return 包含业务结果的响应
     */
    @PostMapping("/{id}/members/query")
    @SaCheckPermission("bot:group:view")
    public ApiResponse<List<BotScopeMemberVO>> members(@PathVariable long id,
        @RequestBody(required = false) EmptyDTO ignored) {
        return ApiResponse.ok(AdminBotScopeViewAssembler.toBotScopeMemberVO(botScopeManagementService.members(id)));
    }

    /**
     * 更新成员。
     *
     * @param scopeId 作用域标识
     * @param memberId 群成员标识
     * @param request 业务输入中的机器人作用域成员更新
     * @return 本次操作的响应状态
     */
    @PostMapping("/{scopeId}/members/{memberId}/update")
    @SaCheckPermission("bot:group:update")
    public ApiResponse<Void> updateMember(@PathVariable long scopeId, @PathVariable long memberId,
        @Valid @RequestBody BotScopeMemberUpdateDTO request) {
        botScopeManagementService.updateMember(scopeId, memberId, request);
        return ApiResponse.ok();
    }
}
