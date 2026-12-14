package com.nnm.bot.admin.service.bot.command;

import com.nnm.bot.admin.pojo.dto.bot.command.BotTemplateAssetDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotTemplateAssetImageDTO;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 按主题管理小型模板图片，通过稳定 URI 提供给模板及预览。 */
public interface BotTemplateAssetService {

    /** 验证后发布位图。主题须存在，上传流由调用方关闭。 */
    BotTemplateAssetDTO publish(long themeId, InputStream source, long size) throws IOException;

    /** 按上传时间从新到旧列出主题下已发布的素材。 */
    List<BotTemplateAssetDTO> list(long themeId);

    /** 删除指定主题内的素材，重复删除同一标识不产生副作用。 */
    void delete(long themeId, UUID assetId);

    /** 读取按摘要发布的公共素材，未命中或版本错误时返回空。 */
    Optional<BotTemplateAssetImageDTO> builtIn(String fileName, String version) throws IOException;

    /** 读取指定主题和素材标识对应的公开位图，缺失时返回空。 */
    Optional<BotTemplateAssetImageDTO> image(long themeId, UUID assetId) throws IOException;
}
