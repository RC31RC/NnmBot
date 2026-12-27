package com.nnm.bot.admin.service.bot.command.impl;

import com.nnm.bot.admin.pojo.dto.bot.command.BotTemplateBodyDTO;
import com.nnm.bot.admin.repository.bot.command.BotCommandTemplateRepository;
import com.nnm.bot.core.plugin.api.CommandTemplateDTO;
import com.nnm.bot.core.plugin.api.CommandTemplateKeyDTO;
import com.nnm.bot.core.plugin.api.CommandTemplateLoader;
import jakarta.annotation.Resource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/** 在管理模块内把单主题投影组装为只读场景索引，每次至多持有一个主题的查询结果。 */
@Service
public class DatabaseCommandTemplateLoader implements CommandTemplateLoader {
    /** 只查询启用场景，模板管理列表的草稿和停用项不进入运行时。 */
    @Resource
    private BotCommandTemplateRepository botCommandTemplateRepository;

    /** {@inheritDoc} */
    @Override
    public List<Long> activeThemeIds() {
        return botCommandTemplateRepository.findActiveThemeIds();
    }

    /** {@inheritDoc} 同一命令场景重复时拒绝整个主题，避免任意一条覆盖另一条。 */
    @Override
    public Map<CommandTemplateKeyDTO, CommandTemplateDTO> loadTheme(long themeId) {
        Map<CommandTemplateKeyDTO, CommandTemplateDTO> templates = new HashMap<>();
        for (BotTemplateBodyDTO entry : botCommandTemplateRepository.loadThemeTemplates(themeId)) {
            CommandTemplateKeyDTO key = new CommandTemplateKeyDTO(entry.commandCode(), entry.scene());
            if (templates.putIfAbsent(key, new CommandTemplateDTO(entry.code(), entry.html())) != null) {
                throw new IllegalStateException("同一主题存在重复的启用场景，主题 " + themeId + "，场景 " + key);
            }
        }
        return Map.copyOf(templates);
    }
}
