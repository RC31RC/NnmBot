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
    private BotTemplateManagementService service;

    /** @return 所有可选主题，群组编辑只需要这份摘要 */
    @PostMapping("/themes/query")
    @SaCheckPermission(value = {"bot:command:view", "bot:group:view"}, mode = SaMode.OR)
    public ApiResponse<List<BotTemplateThemeVO>> themes() {
        return ApiResponse.ok(service.themes().stream().map(this::themeView).toList());
    }

    /** 新增主题，返回供编辑与群组绑定使用的主键。 */
    @PostMapping("/themes")
    @SaCheckPermission("bot:command:update")
    public ApiResponse<Long> createTheme(@Valid @RequestBody BotTemplateThemeSaveDTO request) {
        return ApiResponse.ok(service.createTheme(request));
    }

    /** 修改主题名称和说明。 */
    @PostMapping("/themes/{id}/update")
    @SaCheckPermission("bot:command:update")
    public ApiResponse<Void> updateTheme(@PathVariable long id, @Valid @RequestBody BotTemplateThemeSaveDTO request) {
        service.updateTheme(id, request);
        return ApiResponse.ok();
    }

    /** @return 每套主题及其模板原文，供前端绘制缩略图 */
    @PostMapping("/query")
    @SaCheckPermission("bot:command:view")
    public ApiResponse<List<BotTemplateThemeTemplatesVO>> list() {
        return ApiResponse.ok(service.list().stream().map(row -> new BotTemplateThemeTemplatesVO(themeView(row.theme()),
            AdminBotCommandViewAssembler.toBotTemplateVO(row.templates()))).toList());
    }

    private BotTemplateThemeVO themeView(BotTemplateThemeDTO theme) {
        return new BotTemplateThemeVO(theme.id(), theme.name(), theme.description(), theme.defaultTheme());
    }

    @PostMapping
    @SaCheckPermission("bot:command:update")
    public ApiResponse<Long> create(@Valid @RequestBody BotTemplateSaveDTO request) {
        return ApiResponse.ok(service.create(request));
    }

    @PostMapping("/{id}/update")
    @SaCheckPermission("bot:command:update")
    public ApiResponse<Void> update(@PathVariable long id, @Valid @RequestBody BotTemplateSaveDTO request) {
        service.update(id, request);
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/delete")
    @SaCheckPermission("bot:command:update")
    public ApiResponse<Void> delete(@PathVariable long id) {
        service.delete(id);
        return ApiResponse.ok();
    }
}
