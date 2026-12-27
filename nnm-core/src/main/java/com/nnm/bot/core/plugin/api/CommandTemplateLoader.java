package com.nnm.bot.core.plugin.api;

import java.util.List;
import java.util.Map;

/** 读取启用模板的主题清单与单个主题的完整场景，禁止按群或逐模板查询。 */
public interface CommandTemplateLoader {
    /** 启动和定时补偿时只读取主题标识。 */
    List<Long> activeThemeIds();

    /** 只装载指定主题。删除或全部停用时返回空映射，查询失败时抛出异常。 */
    Map<CommandTemplateKeyDTO, CommandTemplateDTO> loadTheme(long themeId);
}
