package com.nnm.bot.admin.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.nnm.bot.admin.controller.assembler.bot.AdminBotCommandViewAssembler;
import com.nnm.bot.admin.pojo.dto.bot.command.BotTemplateAssetDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotTemplateDeleteDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotTemplateSaveDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotTemplateThemeDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotTemplateThemeDeleteDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotTemplateThemeSaveDTO;
import com.nnm.bot.admin.pojo.vo.bot.command.BotTemplateAssetVO;
import com.nnm.bot.admin.pojo.vo.bot.command.BotTemplateThemeTemplatesVO;
import com.nnm.bot.admin.pojo.vo.bot.command.BotTemplateThemeVO;
import com.nnm.bot.admin.service.bot.command.BotTemplateAssetService;
import com.nnm.bot.admin.service.bot.command.BotTemplateManagementService;
import com.nnm.bot.common.response.ApiResponse;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.UUID;

/** 管理命令回复模板及其展示内容。 */
@RestController
@RequestMapping("/api/admin/bot-templates")
public class BotTemplateManagementController {

    @Resource
    private BotTemplateManagementService botTemplateManagementService;

    /** 发布主题图片并生成模板可引用的地址。 */
    @Resource
    private BotTemplateAssetService botTemplateAssetService;

    /** 将小型位图发布于指定主题，返回可粘贴到 HTML 的相对 URI。 */
    @PostMapping(path = "/themes/{themeId}/assets", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @SaCheckPermission("bot:command:update")
    public ApiResponse<BotTemplateAssetVO> uploadAsset(
        @PathVariable
        long themeId,
        @RequestPart("file")
        MultipartFile file) throws IOException {
        try (InputStream input = file.getInputStream()) {
            return ApiResponse.ok(assetView(botTemplateAssetService.publish(themeId, input, file.getSize())));
        }
    }

    /** 列出主题素材库供预览和复制引用。 */
    @PostMapping("/themes/{themeId}/assets/query")
    @SaCheckPermission("bot:command:view")
    public ApiResponse<List<BotTemplateAssetVO>> assets(
        @PathVariable
        long themeId) {
        return ApiResponse.ok(botTemplateAssetService.list(themeId).stream().map(this::assetView).toList());
    }

    /** 从当前主题的素材库移除指定图片。 */
    @PostMapping("/themes/{themeId}/assets/{assetId}/delete")
    @SaCheckPermission("bot:command:update")
    public ApiResponse<Void> deleteAsset(
        @PathVariable
        long themeId,
        @PathVariable
        UUID assetId) {
        botTemplateAssetService.delete(themeId, assetId);
        return ApiResponse.ok();
    }

    /** 转换上传和列表共用的素材视图。 */
    private BotTemplateAssetVO assetView(BotTemplateAssetDTO asset) {
        return new BotTemplateAssetVO(asset.id(), asset.uri(), asset.size());
    }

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

    /** 将使用该主题的群组迁到指定主题，随后删除原主题及其模板。 */
    @PostMapping("/themes/{id}/delete")
    @SaCheckPermission("bot:command:update")
    public ApiResponse<Void> deleteTheme(
        @PathVariable
        long id,
        @Valid
        @RequestBody
        BotTemplateThemeDeleteDTO request) {
        botTemplateManagementService.deleteTheme(id, request.replacementThemeId());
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
        return new BotTemplateThemeVO(theme.id(), theme.name(), theme.description(), theme.defaultTheme(),
            theme.groupCount());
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
     * 删除单个模板，并在场景仍被使用时切换到指定替换模板。
     *
     * @param id 目标机器人模板管理的标识
     * @param request 可选的同场景替换模板
     * @return 本次操作的响应状态
     */
    @PostMapping("/{id}/delete")
    @SaCheckPermission("bot:command:update")
    public ApiResponse<Void> delete(
        @PathVariable
        long id,
        @Valid
        @RequestBody(required = false)
        BotTemplateDeleteDTO request) {
        botTemplateManagementService.delete(id, request == null ? null : request.replacementTemplateId());
        return ApiResponse.ok();
    }
}
