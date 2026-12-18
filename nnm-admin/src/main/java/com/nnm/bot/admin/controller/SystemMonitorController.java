package com.nnm.bot.admin.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.hutool.core.util.ObjUtil;
import com.nnm.bot.admin.controller.assembler.AdminSystemViewAssembler;
import com.nnm.bot.admin.pojo.query.system.OperationLogQuery;
import com.nnm.bot.admin.pojo.vo.system.OperationLogVO;
import com.nnm.bot.admin.pojo.vo.system.SessionVO;
import com.nnm.bot.admin.service.system.OnlineSessionService;
import com.nnm.bot.admin.pojo.vo.system.PerformanceClusterVO;
import com.nnm.bot.admin.service.system.PerformanceMonitorService;
import com.nnm.bot.admin.service.system.OperationAuditService;
import com.nnm.bot.common.response.ApiResponse;
import com.nnm.bot.common.response.PageResult;
import com.nnm.bot.common.web.EmptyDTO;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

/** 汇总管理端运行状态、任务和在线会话信息。 */
@RestController
@RequestMapping("/api/admin")
public class SystemMonitorController {

    @Resource
    private OperationAuditService operationAuditService;
    @Resource
    private OnlineSessionService onlineSessionService;
    /** 当前集群的实例性能读数。 */
    @Resource
    private PerformanceMonitorService performanceMonitorService;

    /** 获取集群当前有效的监控快照。 */
    @PostMapping("/performance/query")
    @SaCheckPermission("system:performance:view")
    public ApiResponse<PerformanceClusterVO> performance(
        @RequestBody(required = false)
        EmptyDTO ignored) {
        return ApiResponse.ok(performanceMonitorService.cluster());
    }

    /**
     * 返回操作{@code Logs}。
     *
     * @param request 业务输入中的操作日志查询
     * @return 包含页面结果的响应
     */
    @PostMapping("/operation-logs/query")
    @SaCheckPermission("system:audit:view")
    public ApiResponse<PageResult<OperationLogVO>> operationLogs(@RequestBody OperationLogQuery request) {
        return ApiResponse
            .ok(AdminSystemViewAssembler.toOperationLogPage(operationAuditService.logs(request.operatorName(),
                ObjUtil.defaultIfNull(request.current(), 1), ObjUtil.defaultIfNull(request.size(), 20))));
    }

    /**
     * 返回{@code sessions}。
     *
     * @param ignored 框架回调要求传入的参数
     * @return 包含业务结果的响应
     */
    @PostMapping("/sessions/query")
    @SaCheckPermission("system:session:view")
    public ApiResponse<List<SessionVO>> sessions(@RequestBody(required = false) EmptyDTO ignored) {
        return ApiResponse.ok(AdminSystemViewAssembler.toSessions(onlineSessionService.sessions()));
    }

    /**
     * 返回{@code kickout}。
     *
     * @param token 令牌
     * @return 本次操作的响应状态
     */
    @PostMapping("/sessions/{token}/delete")
    @SaCheckPermission("system:session:kickout")
    public ApiResponse<Void> kickout(@PathVariable String token) {
        onlineSessionService.kickout(token);
        return ApiResponse.ok();
    }
}
