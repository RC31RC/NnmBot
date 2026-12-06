package com.nnm.bot.admin.controller;

import com.nnm.bot.admin.pojo.vo.bot.channel.OneBotAccountProbeVO;
import com.nnm.bot.admin.pojo.vo.bot.channel.BotChannelInstanceVO;
import com.nnm.bot.admin.controller.assembler.bot.AdminBotChannelViewAssembler;
import cn.dev33.satoken.annotation.SaCheckPermission;
import com.nnm.bot.admin.pojo.dto.bot.channel.BotChannelInstanceDTO;
import com.nnm.bot.admin.pojo.query.bot.channel.OneBotAccountProbeQuery;
import com.nnm.bot.admin.pojo.dto.bot.channel.OneBotAccountProbeDTO;
import com.nnm.bot.admin.pojo.dto.bot.channel.OneBotInstanceSaveDTO;
import com.nnm.bot.admin.pojo.dto.bot.channel.QqOfficialInstanceSaveDTO;
import com.nnm.bot.admin.service.bot.channel.BotChannelManagementService;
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

/** 管理 OneBot 与 QQ 官方渠道实例配置和连接生命周期。 */
@RestController
@RequestMapping("/api/admin/bot-instances")
public class BotChannelManagementController {

    @Resource
    private BotChannelManagementService botChannelManagementService;

    /**
     * 返回实例集合。
     *
     * @param ignored 框架回调要求传入的参数
     * @return 包含业务结果的响应
     */
    @PostMapping("/query")
    @SaCheckPermission("bot:instance:view")
    public ApiResponse<List<BotChannelInstanceVO>> instances(@RequestBody(required = false) EmptyDTO ignored) {
        return ApiResponse
            .ok(AdminBotChannelViewAssembler.toBotChannelInstanceVO(botChannelManagementService.instances()));
    }

    /**
     * 创建OneBot。
     *
     * @param request 业务输入中的OneBot实例保存
     * @return 包含长整数的响应
     */
    @PostMapping("/onebot")
    @SaCheckPermission("bot:instance:create")
    public ApiResponse<Long> createOneBot(@Valid @RequestBody OneBotInstanceSaveDTO request) {
        return ApiResponse.ok(botChannelManagementService.createOneBot(request));
    }

    /**
     * 更新OneBot。
     *
     * @param id 目标机器人渠道管理的标识
     * @param request 业务输入中的OneBot实例保存
     * @return 本次操作的响应状态
     */
    @PostMapping("/onebot/{id}/update")
    @SaCheckPermission("bot:instance:update")
    public ApiResponse<Void> updateOneBot(@PathVariable long id, @Valid @RequestBody OneBotInstanceSaveDTO request) {
        botChannelManagementService.updateOneBot(id, request);
        return ApiResponse.ok();
    }

    /**
     * 创建QQ 官方。
     *
     * @param request 业务输入中的QQ 官方实例保存
     * @return 包含长整数的响应
     */
    @PostMapping("/qq-official")
    @SaCheckPermission("bot:instance:create")
    public ApiResponse<Long> createQqOfficial(@Valid @RequestBody QqOfficialInstanceSaveDTO request) {
        return ApiResponse.ok(botChannelManagementService.createQqOfficial(request));
    }

    /**
     * 更新QQ 官方。
     *
     * @param id 目标机器人渠道管理的标识
     * @param request 业务输入中的QQ 官方实例保存
     * @return 本次操作的响应状态
     */
    @PostMapping("/qq-official/{id}/update")
    @SaCheckPermission("bot:instance:update")
    public ApiResponse<Void> updateQqOfficial(@PathVariable long id,
        @Valid @RequestBody QqOfficialInstanceSaveDTO request) {
        botChannelManagementService.updateQqOfficial(id, request);
        return ApiResponse.ok();
    }

    /**
     * 删除机器人渠道管理。
     *
     * @param id 目标机器人渠道管理的标识
     * @return 本次操作的响应状态
     */
    @PostMapping("/{id}/delete")
    @SaCheckPermission("bot:instance:delete")
    public ApiResponse<Void> delete(@PathVariable long id) {
        botChannelManagementService.delete(id);
        return ApiResponse.ok();
    }

    /**
     * 启动机器人渠道管理。
     *
     * @param id 目标机器人渠道管理的标识
     * @return 本次操作的响应状态
     */
    @PostMapping("/{id}/start")
    @SaCheckPermission("bot:instance:operate")
    public ApiResponse<Void> start(@PathVariable long id) {
        botChannelManagementService.start(id);
        return ApiResponse.ok();
    }

    /**
     * 停止机器人渠道管理。
     *
     * @param id 目标机器人渠道管理的标识
     * @return 本次操作的响应状态
     */
    @PostMapping("/{id}/stop")
    @SaCheckPermission("bot:instance:operate")
    public ApiResponse<Void> stop(@PathVariable long id) {
        botChannelManagementService.stop(id);
        return ApiResponse.ok();
    }

    /**
     * 探测OneBot。
     *
     * @param request 业务输入中的OneBot账号探测查询
     * @return 包含OneBot账号探测VO的响应
     */
    @PostMapping("/onebot/probe")
    @SaCheckPermission("bot:instance:probe")
    public ApiResponse<OneBotAccountProbeVO> probeOneBot(@Valid @RequestBody OneBotAccountProbeQuery request) {
        return ApiResponse
            .ok(AdminBotChannelViewAssembler.toOneBotAccountProbeVO(botChannelManagementService.probeOneBot(request)));
    }
}
