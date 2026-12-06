package com.nnm.bot.admin.controller;

import com.nnm.bot.admin.pojo.dto.bot.command.BotTemplateThemeDTO;
import com.nnm.bot.admin.pojo.vo.bot.command.BotTemplateThemeTemplatesVO;
import com.nnm.bot.admin.pojo.vo.bot.command.BotTemplateThemeVO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotTemplateThemeSaveDTO;
import cn.dev33.satoken.annotation.SaMode;
import com.nnm.bot.admin.controller.assembler.bot.AdminBotCommandViewAssembler;
import cn.dev33.satoken.annotation.SaCheckPermission;
import com.nnm.bot.admin.pojo.dto.bot.command.BotTemplateSaveDTO;
import com.nnm.bot.admin.service.bot.command.BotTemplateManagementService;
import com.nnm.bot.common.response.ApiResponse;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 管理命令回复模板及其展示内容。 */
@RestController
@RequestMapping("/api/admin/bot-templates")
public class BotTemplateManagementController {

    @Resource
    private BotTemplateManagementService botTemplateManagementService;

    /** @return 所有可选主题，群组编辑只需要这份摘要 */
    @PostMapping("/themes/query")
    @SaCheckPermission(value = {"bot:command:view", "bot:group:view"}, mode = SaMode.OR)
    public ApiResponse<List<BotTemplateThemeVO>> themes() {
        return ApiResponse.ok(botTemplateManagementService.themes().stream().map(this::themeView).toList());
    }

    /** 新增主题，返回供编辑与群组绑定使用的主键。 */
    @PostMapping("/themes")
    @SaCheckPermission("bot:command:update")
    public ApiResponse<Long> createTheme(@Valid @RequestBody BotTemplateThemeSaveDTO request) {
        return ApiResponse.ok(botTemplateManagementService.createTheme(request));
    }

    /** 修改主题名称和说明。 */
    @PostMapping("/themes/{id}/update")
    @SaCheckPermission("bot:command:update")
    public ApiResponse<Void> updateTheme(@PathVariable long id, @Valid @RequestBody BotTemplateThemeSaveDTO request) {
        botTemplateManagementService.updateTheme(id, request);
        return ApiResponse.ok();
    }

    /** @return 每套主题及其模板原文，供前端绘制缩略图 */
    @PostMapping("/query")
    @SaCheckPermission("bot:command:view")
    public ApiResponse<List<BotTemplateThemeTemplatesVO>> list() {
        return ApiResponse.ok(botTemplateManagementService.list().stream()
            .map(row -> new BotTemplateThemeTemplatesVO(themeView(row.theme()),
                AdminBotCommandViewAssembler.toBotTemplateVO(row.templates())))
            .toList());
    }

    /**
     * 返回主题展示视图。
     *
     * @param theme 主题
     * @return 机器人模板主题
     */
    private BotTemplateThemeVO themeView(BotTemplateThemeDTO theme) {
        return new BotTemplateThemeVO(theme.id(), theme.name(), theme.description(), theme.defaultTheme());
    }

    /**
     * 创建机器人模板管理。
     *
     * @param request 业务输入中的机器人模板保存
     * @return 包含长整数的响应
     */
    @PostMapping
    @SaCheckPermission("bot:command:update")
    public ApiResponse<Long> create(@Valid @RequestBody BotTemplateSaveDTO request) {
        return ApiResponse.ok(botTemplateManagementService.create(request));
    }

    /**
     * 更新机器人模板管理。
     *
     * @param id 目标机器人模板管理的标识
     * @param request 业务输入中的机器人模板保存
     * @return 本次操作的响应状态
     */
    @PostMapping("/{id}/update")
    @SaCheckPermission("bot:command:update")
    public ApiResponse<Void> update(@PathVariable long id, @Valid @RequestBody BotTemplateSaveDTO request) {
        botTemplateManagementService.update(id, request);
        return ApiResponse.ok();
    }

    /**
     * 删除机器人模板管理。
     *
     * @param id 目标机器人模板管理的标识
     * @return 本次操作的响应状态
     */
    @PostMapping("/{id}/delete")
    @SaCheckPermission("bot:command:update")
    public ApiResponse<Void> delete(@PathVariable long id) {
        botTemplateManagementService.delete(id);
        return ApiResponse.ok();
    }
}
