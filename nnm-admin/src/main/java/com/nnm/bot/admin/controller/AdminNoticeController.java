package com.nnm.bot.admin.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;
import cn.dev33.satoken.stp.StpUtil;
import com.nnm.bot.admin.pojo.dto.system.notification.AdminNoticeDismissDTO;
import com.nnm.bot.admin.pojo.dto.system.notification.AdminNoticePublishDTO;
import com.nnm.bot.admin.pojo.query.system.notification.AdminNoticeQuery;
import com.nnm.bot.admin.pojo.vo.system.notification.AdminNoticeInboxVO;
import com.nnm.bot.admin.pojo.vo.system.notification.AdminNoticeVO;
import com.nnm.bot.admin.service.system.notification.AdminNoticeService;
import com.nnm.bot.common.response.ApiResponse;
import com.nnm.bot.common.response.PageResult;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 管理员个人通知查询与超级管理员公告发布。 */
@RestController
@RequestMapping("/api/admin/notices")
public class AdminNoticeController {
    /** 按当前管理员的权限和任务状态分栏。 */
    @Resource
    private AdminNoticeService adminNoticeService;

    /**
     * 获取当前管理员的收件箱摘要。
     *
     * @return 包含业务结果的响应
     */
    @PostMapping("/list")
    @SaCheckPermission("system:notification:view")
    public ApiResponse<AdminNoticeInboxVO> list() {
        return ApiResponse.ok(adminNoticeService.list(StpUtil.getLoginIdAsLong()));
    }

    /**
     * 分页查询当前管理员在指定栏目的历史提醒。
     *
     * @param query 栏目和分页位置
     * @return 匹配到的历史记录
     */
    @PostMapping("/history")
    @SaCheckPermission("system:notification:view")
    public ApiResponse<PageResult<AdminNoticeVO>> history(@Valid @RequestBody AdminNoticeQuery query) {
        return ApiResponse.ok(adminNoticeService.history(StpUtil.getLoginIdAsLong(), query));
    }

    /**
     * 发布后台通知。
     *
     * @param request 业务输入中的后台通知{@code Publish}
     * @return 本次操作的响应状态
     */
    @PostMapping("/publish")
    @SaCheckPermission("system:notification:publish")
    @SaCheckRole("R_SUPER")
    public ApiResponse<Void> publish(@Valid @RequestBody AdminNoticePublishDTO request) {
        adminNoticeService.publish(StpUtil.getLoginIdAsLong(), request);
        return ApiResponse.ok();
    }

    /**
     * 关闭当前管理员的一条提醒。
     *
     * @param id 目标后台通知的标识
     * @return 本次操作的响应状态
     */
    @PostMapping("/{id}/dismiss")
    @SaCheckPermission("system:notification:view")
    public ApiResponse<Void> dismiss(@PathVariable String id) {
        adminNoticeService.dismiss(StpUtil.getLoginIdAsLong(), id);
        return ApiResponse.ok();
    }

    /**
     * 关闭当前栏目内的全部提醒。
     *
     * @param request 要关闭的栏目
     * @return 本次操作的响应状态
     */
    @PostMapping("/dismiss-all")
    @SaCheckPermission("system:notification:view")
    public ApiResponse<Void> dismissAll(@Valid @RequestBody AdminNoticeDismissDTO request) {
        adminNoticeService.dismissAll(StpUtil.getLoginIdAsLong(), request.channel());
        return ApiResponse.ok();
    }
}
