package com.nnm.bot.mcp.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import com.nnm.bot.common.response.ApiResponse;
import com.nnm.bot.mcp.pojo.vo.AgentTicketVO;
import com.nnm.bot.mcp.service.AgentService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 仅给 Art Bot 签发群身份票据，问题和模型答复都不经过这里。 */
@RestController
@RequestMapping("/api/admin/agent")
public class AgentTicketController {
    /** 获取当前用户已授权的本人身份。 */
    @Resource
    private AgentService agentService;

    /** 浏览器不能代传用户或群成员信息。 */
    @PostMapping("/ticket")
    @SaCheckPermission("bot:command:view")
    public ApiResponse<AgentTicketVO> issueTicket() {
        return ApiResponse.ok(agentService.issueTicket(StpUtil.getLoginIdAsLong()));
    }
}
