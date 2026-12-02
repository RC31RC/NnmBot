package com.nnm.bot.admin.adapter.command;

import com.nnm.bot.admin.repository.bot.command.BotCommandTemplateRepository;
import com.nnm.bot.core.plugin.api.CommandTemplateDTO;
import com.nnm.bot.core.plugin.api.CommandTemplateProvider;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene;
import jakarta.annotation.Resource;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** 按主题和插件场景从数据库读取单份有效模板。 */
@Component
public class DatabaseCommandTemplateProvider implements CommandTemplateProvider {

    @Resource
    private BotCommandTemplateRepository repository;

    @Override
    public Optional<CommandTemplateDTO> find(long themeId, String commandCode, CommandTemplateScene scene) {
        return repository.findActive(themeId, commandCode, scene.code());
    }
}
