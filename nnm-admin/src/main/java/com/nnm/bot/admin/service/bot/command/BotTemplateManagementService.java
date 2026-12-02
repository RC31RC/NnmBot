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
    long createTheme(BotTemplateThemeSaveDTO request);

    /** 更新指定主题的信息。 */
    void updateTheme(long id, BotTemplateThemeSaveDTO request);

    /** @return 每套主题及其全部模板，包含空主题与停用模板 */
    List<BotTemplateThemeTemplatesDTO> list();

    /** 创建模板并返回其主键。 */
    long create(BotTemplateSaveDTO request);

    /** 修改指定模板的 HTML、启用状态及命令场景。 */
    void update(long id, BotTemplateSaveDTO request);

    /** 删除指定模板；对应的场景此后走纯文本降级。 */
    void delete(long id);
}
