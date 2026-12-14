package com.nnm.bot.core.plugin.api;

import com.nnm.bot.core.plugin.constant.CommandTemplateScene;
import java.util.Optional;

/** 为群组主题查找一个命令回复场景的有效模板。 */
public interface CommandTemplateProvider {

    /**
     * 查询指定主题中的模板。
     *
     * @param themeId 来源逻辑群组绑定的主题
     * @param commandCode 插件的稳定命令编码
     * @param scene 插件选中的图片场景
     * @return 启用的模板，缺失时为空
     */
    Optional<CommandTemplateDTO> find(long themeId, String commandCode, CommandTemplateScene scene);

    /** 查询该逻辑群组当前主题的启用模板，缺失时返回空。 */
    Optional<CommandTemplateDTO> findForGroup(long groupId, String commandCode, CommandTemplateScene scene);
}
