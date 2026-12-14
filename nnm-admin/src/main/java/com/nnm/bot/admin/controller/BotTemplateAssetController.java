package com.nnm.bot.admin.controller;

import com.nnm.bot.admin.service.bot.command.BotTemplateAssetService;
import com.nnm.bot.core.plugin.constant.CommandTemplateConstants;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.time.Duration;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** 以稳定资源地址提供已发布的模板图片，供 Chromium 和管理端预览读取。 */
@Controller
@RequestMapping(CommandTemplateConstants.PUBLIC_ASSET_PATH)
public class BotTemplateAssetController {
    /** 按不可变资源标识读取已发布的位图。 */
    @Resource
    private BotTemplateAssetService botTemplateAssetService;

    /** 读取模板使用的内置徽记或晶石面料，文件名限定在专用资源目录。 */
    @GetMapping("/built-in/{fileName}")
    public ResponseEntity<byte[]> builtIn(
        @PathVariable
        String fileName,
        @RequestParam("v")
        String version) throws IOException {
        return botTemplateAssetService.builtIn(fileName, version)
            .map(image -> ResponseEntity.ok().contentType(MediaType.parseMediaType(image.contentType()))
                .contentLength(image.bytes().length)
                .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePublic().immutable())
                // Chromium 的 CSS mask 从独立文档加载，只允许公开的不可变素材跨域读取。
                .header("Access-Control-Allow-Origin", "*")
                .header("X-Content-Type-Options", "nosniff").body(image.bytes()))
            .orElseGet(() -> ResponseEntity.notFound().cacheControl(CacheControl.noStore()).build());
    }

    /** 只读已发布的模板位图，不提供查询、枚举或通用对象访问。 */
    @GetMapping("/{themeId}/{assetId}")
    public ResponseEntity<byte[]> image(
        @PathVariable
        long themeId,
        @PathVariable
        UUID assetId) throws IOException {
        return botTemplateAssetService.image(themeId, assetId)
            .map(image -> ResponseEntity.ok().contentType(MediaType.parseMediaType(image.contentType()))
                .contentLength(image.bytes().length).cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff").body(image.bytes()))
            .orElseGet(() -> ResponseEntity.notFound().cacheControl(CacheControl.noStore()).build());
    }
}
