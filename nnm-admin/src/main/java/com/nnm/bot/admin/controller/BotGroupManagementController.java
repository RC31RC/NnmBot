package com.nnm.bot.admin.controller;

import com.nnm.bot.admin.pojo.vo.bot.notification.BotNotificationPreviewVO;
import com.nnm.bot.admin.pojo.vo.bot.notification.BotNotificationJobVO;
import com.nnm.bot.admin.pojo.vo.bot.group.BotGroupVO;
import com.nnm.bot.admin.pojo.vo.bot.group.BotGroupMemberVO;
import com.nnm.bot.admin.pojo.vo.bot.group.BotGroupBindingPreviewVO;
import com.nnm.bot.admin.controller.assembler.bot.AdminBotNotificationViewAssembler;
import com.nnm.bot.admin.controller.assembler.bot.AdminBotGroupViewAssembler;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupBotSaveDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupBotUpdateDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupCreateDTO;
import com.nnm.bot.admin.pojo.dto.bot.notification.BotGroupNotificationDTO;
import com.nnm.bot.admin.service.bot.notification.BotGroupNotificationService;
import com.nnm.bot.admin.service.bot.notification.BotNotificationJobService;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupMemberPointsUpdateDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupMemberUpdateDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupUpdateDTO;
import com.nnm.bot.admin.service.bot.group.BotGroupManagementService;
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
import java.util.UUID;

/** 管理逻辑群组、成员及机器人绑定关系。 */
@RestController
@RequestMapping("/api/admin/bot-groups")
public class BotGroupManagementController {

    @Resource
    private BotGroupManagementService botGroupManagementService;
    @Resource
    private BotGroupNotificationService botGroupNotificationService;
    @Resource
    private BotNotificationJobService botNotificationJobService;

    /**
     * list机器人业务群管理。
     *
     * @param ignored 框架回调要求传入的参数
     * @return 包含业务结果的响应
     */
    @PostMapping("/query")
    @SaCheckPermission("bot:group:view")
    public ApiResponse<List<BotGroupVO>> list(@RequestBody(required = false) EmptyDTO ignored) {
        return ApiResponse.ok(AdminBotGroupViewAssembler.toBotGroupVO(botGroupManagementService.list()));
    }

    /**
     * 发送通知。
     *
     * @param request 业务输入中的机器人业务群通知
     * @return 包含机器人预约通知作业VO的响应
     */
    @PostMapping("/notifications")
    @SaCheckPermission("bot:notification:send")
    public ApiResponse<BotNotificationJobVO> sendNotification(@Valid @RequestBody BotGroupNotificationDTO request) {
        return ApiResponse.ok(AdminBotNotificationViewAssembler
            .toBotNotificationJobVO(botNotificationJobService.submit(StpUtil.getLoginIdAsLong(), request)));
    }

    /**
     * 返回通知{@code Jobs}。
     *
     * @return 包含业务结果的响应
     */
    @PostMapping("/notifications/query")
    @SaCheckPermission("bot:notification:send")
    public ApiResponse<List<BotNotificationJobVO>> notificationJobs() {
        return ApiResponse.ok(AdminBotNotificationViewAssembler
            .toBotNotificationJobVO(botNotificationJobService.list(StpUtil.getLoginIdAsLong())));
    }

    /**
     * 取消通知。
     *
     * @param id 目标机器人业务群管理的标识
     * @return 包含机器人预约通知作业VO的响应
     */
    @PostMapping("/notifications/{id}/cancel")
    @SaCheckPermission("bot:notification:send")
    public ApiResponse<BotNotificationJobVO> cancelNotification(@PathVariable UUID id) {
        return ApiResponse.ok(AdminBotNotificationViewAssembler
            .toBotNotificationJobVO(botNotificationJobService.cancel(StpUtil.getLoginIdAsLong(), id)));
    }

    /**
     * 预览通知。
     *
     * @param request 业务输入中的机器人业务群通知
     * @return 包含业务结果的响应
     */
    @PostMapping("/notifications/preview")
    @SaCheckPermission("bot:notification:preview")
    public ApiResponse<List<BotNotificationPreviewVO>>
        previewNotification(@Valid @RequestBody BotGroupNotificationDTO request) {
        return ApiResponse.ok(AdminBotNotificationViewAssembler
            .toBotNotificationPreviewVO(botGroupNotificationService.preview(StpUtil.getLoginIdAsLong(), request)));
    }

    /**
     * 创建机器人业务群管理。
     *
     * @param request 业务输入中的机器人业务群创建
     * @return 包含长整数的响应
     */
    @PostMapping
    @SaCheckPermission("bot:group:update")
    public ApiResponse<Long> create(@Valid @RequestBody BotGroupCreateDTO request) {
        return ApiResponse.ok(botGroupManagementService.create(request));
    }

    /**
     * 预览组更新。
     *
     * @param id 目标机器人业务群管理的标识
     * @param request 业务输入中的机器人业务群更新
     * @return 包含机器人业务群绑定预览VO的响应
     */
    @PostMapping("/{id}/preview")
    @SaCheckPermission("bot:group:update")
    public ApiResponse<BotGroupBindingPreviewVO> previewGroupUpdate(@PathVariable long id,
        @Valid @RequestBody BotGroupUpdateDTO request) {
        return ApiResponse.ok(AdminBotGroupViewAssembler
            .toBotGroupBindingPreviewVO(botGroupManagementService.previewGroupUpdate(id, request)));
    }

    /**
     * 更新机器人业务群管理。
     *
     * @param id 目标机器人业务群管理的标识
     * @param request 业务输入中的机器人业务群更新
     * @return 本次操作的响应状态
     */
    @PostMapping("/{id}/update")
    @SaCheckPermission("bot:group:update")
    public ApiResponse<Void> update(@PathVariable long id, @Valid @RequestBody BotGroupUpdateDTO request) {
        botGroupManagementService.update(id, request);
        return ApiResponse.ok();
    }

    /**
     * 删除机器人业务群管理。
     *
     * @param id 目标机器人业务群管理的标识
     * @return 本次操作的响应状态
     */
    @PostMapping("/{id}/delete")
    @SaCheckPermission("bot:group:delete")
    public ApiResponse<Void> delete(@PathVariable long id) {
        botGroupManagementService.delete(id);
        return ApiResponse.ok();
    }

    /**
     * 预览绑定。
     *
     * @param id 目标机器人业务群管理的标识
     * @param request 业务输入中的机器人业务群机器人保存
     * @return 包含机器人业务群绑定预览VO的响应
     */
    @PostMapping("/{id}/bots/preview")
    @SaCheckPermission("bot:group:update")
    public ApiResponse<BotGroupBindingPreviewVO> previewBinding(@PathVariable long id,
        @Valid @RequestBody BotGroupBotSaveDTO request) {
        return ApiResponse.ok(AdminBotGroupViewAssembler
            .toBotGroupBindingPreviewVO(botGroupManagementService.previewBinding(id, request)));
    }

    /**
     * 预览绑定更新。
     *
     * @param id 目标机器人业务群管理的标识
     * @param bindingId 绑定标识
     * @param request 业务输入中的机器人业务群机器人更新
     * @return 包含机器人业务群绑定预览VO的响应
     */
    @PostMapping("/{id}/bots/{bindingId}/preview")
    @SaCheckPermission("bot:group:update")
    public ApiResponse<BotGroupBindingPreviewVO> previewBindingUpdate(@PathVariable long id,
        @PathVariable long bindingId, @Valid @RequestBody BotGroupBotUpdateDTO request) {
        return ApiResponse.ok(AdminBotGroupViewAssembler
            .toBotGroupBindingPreviewVO(botGroupManagementService.previewBindingUpdate(id, bindingId, request)));
    }

    /**
     * 绑定机器人。
     *
     * @param id 目标机器人业务群管理的标识
     * @param request 业务输入中的机器人业务群机器人保存
     * @return 本次操作的响应状态
     */
    @PostMapping("/{id}/bots")
    @SaCheckPermission("bot:group:update")
    public ApiResponse<Void> bindBot(@PathVariable long id, @Valid @RequestBody BotGroupBotSaveDTO request) {
        botGroupManagementService.bindBot(id, request);
        return ApiResponse.ok();
    }

    /**
     * 解除绑定机器人。
     *
     * @param id 目标机器人业务群管理的标识
     * @param bindingId 绑定标识
     * @return 本次操作的响应状态
     */
    @PostMapping("/{id}/bots/{bindingId}/delete")
    @SaCheckPermission("bot:group:update")
    public ApiResponse<Void> unbindBot(@PathVariable long id, @PathVariable long bindingId) {
        botGroupManagementService.unbindBot(id, bindingId);
        return ApiResponse.ok();
    }

    /**
     * 更新机器人。
     *
     * @param id 目标机器人业务群管理的标识
     * @param bindingId 绑定标识
     * @param request 业务输入中的机器人业务群机器人更新
     * @return 本次操作的响应状态
     */
    @PostMapping("/{id}/bots/{bindingId}/update")
    @SaCheckPermission("bot:group:update")
    public ApiResponse<Void> updateBot(@PathVariable long id, @PathVariable long bindingId,
        @Valid @RequestBody BotGroupBotUpdateDTO request) {
        botGroupManagementService.updateBot(id, bindingId, request);
        return ApiResponse.ok();
    }

    /**
     * 返回成员集合。
     *
     * @param id 目标机器人业务群管理的标识
     * @param ignored 框架回调要求传入的参数
     * @return 包含业务结果的响应
     */
    @PostMapping("/{id}/members/query")
    @SaCheckPermission("bot:group:view")
    public ApiResponse<List<BotGroupMemberVO>> members(@PathVariable long id,
        @RequestBody(required = false) EmptyDTO ignored) {
        return ApiResponse.ok(AdminBotGroupViewAssembler.toBotGroupMemberVO(botGroupManagementService.members(id)));
    }

    /**
     * 更新成员。
     *
     * @param groupId 群组标识
     * @param memberId 群成员标识
     * @param request 业务输入中的机器人业务群成员更新
     * @return 本次操作的响应状态
     */
    @PostMapping("/{groupId}/members/{memberId}/update")
    @SaCheckPermission("bot:group:update")
    public ApiResponse<Void> updateMember(@PathVariable long groupId, @PathVariable long memberId,
        @Valid @RequestBody BotGroupMemberUpdateDTO request) {
        botGroupManagementService.updateMember(groupId, memberId, request);
        return ApiResponse.ok();
    }

    /**
     * 删除成员。
     *
     * @param groupId 群组标识
     * @param memberId 群成员标识
     * @return 本次操作的响应状态
     */
    @PostMapping("/{groupId}/members/{memberId}/delete")
    @SaCheckPermission("bot:group:delete")
    public ApiResponse<Void> deleteMember(@PathVariable long groupId, @PathVariable long memberId) {
        botGroupManagementService.deleteMember(groupId, memberId);
        return ApiResponse.ok();
    }

    /**
     * 更新成员积分。
     *
     * @param groupId 群组标识
     * @param memberId 群成员标识
     * @param request 业务输入中的机器人业务群成员积分更新
     * @return 本次操作的响应状态
     */
    @PostMapping("/{groupId}/members/{memberId}/points/update")
    @SaCheckPermission("bot:group:update")
    public ApiResponse<Void> updateMemberPoints(@PathVariable long groupId, @PathVariable long memberId,
        @Valid @RequestBody BotGroupMemberPointsUpdateDTO request) {
        botGroupManagementService.updateMemberPoints(groupId, memberId, request);
        return ApiResponse.ok();
    }
}
