package com.nnm.bot.admin.service.bot.command;

import com.nnm.bot.admin.pojo.dto.bot.command.BotTemplateSaveDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotTemplateThemeDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotTemplateThemeSaveDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotTemplateThemeTemplatesDTO;
import java.util.List;

/** 管理群组可选主题及每个命令场景的 HTML 模板。 */
public interface BotTemplateManagementService {

    /** @return 主题清单，默认主题在前 */
    List<BotTemplateThemeDTO> themes();

    /** 创建空主题并返回其主键。 */
    long createTheme(BotTemplateThemeSaveDTO botTemplateThemeSaveDTO);

    /** 更新指定主题的信息。 */
    void updateTheme(long id, BotTemplateThemeSaveDTO botTemplateThemeSaveDTO);

    /** 将使用者迁到另一主题后删除指定主题及其全部模板。 */
    void deleteTheme(long id, long replacementThemeId);

    /** @return 每套主题及其全部模板，包含空主题与停用模板 */
    List<BotTemplateThemeTemplatesDTO> list();

    /** 创建模板并返回其主键。 */
    long create(BotTemplateSaveDTO botTemplateSaveDTO);

    /** 修改指定模板的 HTML、启用状态及命令场景。 */
    void update(long id, BotTemplateSaveDTO botTemplateSaveDTO);

    /** 删除指定模板；使用中的场景先切换到提供的同场景模板。 */
    void delete(long id, Long replacementTemplateId);
}
