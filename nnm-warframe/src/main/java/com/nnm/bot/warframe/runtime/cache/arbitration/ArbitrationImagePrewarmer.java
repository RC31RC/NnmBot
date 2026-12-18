package com.nnm.bot.warframe.runtime.cache.arbitration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.core.messaging.render.BotImageRenderer;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.CommandTemplateDTO;
import com.nnm.bot.core.plugin.api.CommandTemplateProvider;
import com.nnm.bot.core.plugin.api.ReplyBlock.HtmlData;
import com.nnm.bot.core.plugin.constant.CommandTemplateConstants;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene.Common;
import com.nnm.bot.core.plugin.registry.CommandRegistry;
import com.nnm.bot.core.plugin.registry.RuntimeCommand;
import com.nnm.bot.core.plugin.response.TemplateVariables;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.plugin.runtime.arbitration.ArbitrationPlugin;
import com.nnm.bot.warframe.runtime.cache.worldstate.WorldStateCommandImageCache;
import jakarta.annotation.Resource;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * 复用正常命令缓存入口预热每日仲裁图片。
 */
@Slf4j
@Component
public class ArbitrationImagePrewarmer {

    @Resource
    private ArbitrationPlugin arbitrationPlugin;
    @Resource
    private CommandRegistry commandRegistry;
    @Resource
    private WorldStateCommandImageCache worldStateCommandImageCache;
    @Resource
    private ObjectProvider<BotImageRenderer> botImageRendererProvider;
    @Resource
    private ObjectMapper objectMapper;
    @Resource
    private ObjectProvider<CommandTemplateProvider> commandTemplateProviderLookup;

    /**
     * 判断是否满足预热每日仲裁图片条件。
     *
     * @return 满足本方法说明的业务条件时返回真，否则返回假。
     */
    public boolean prewarmDailyArbitrationImage() {
        Optional<RuntimeCommand> command = commandRegistry.command(WarframeCommandCodes.ARBITRATION);
        if (command.isEmpty() || !command.get().configuration().enabled()) {
            log.debug("Skip arbitration image prewarm because image output is not configured");
            return false;
        }

        // 每日任务只预热默认主题，其他主题首次使用时按实际模板缓存。
        CommandTemplateProvider commandTemplateProvider = commandTemplateProviderLookup.getIfAvailable();
        CommandTemplateDTO template = commandTemplateProvider == null ? null
            : commandTemplateProvider
                .find(CommandTemplateConstants.DEFAULT_THEME_ID, WarframeCommandCodes.ARBITRATION, Common.PRIMARY)
                .orElse(null);
        if (template == null)
            return false;

        BotImageRenderer renderer = botImageRendererProvider.getIfAvailable();
        if (renderer == null) {
            log.debug("Skip arbitration image prewarm because image renderer is unavailable");
            return false;
        }

        CommandResult commandResult = arbitrationPlugin.view();
        HtmlData<?> dataBlock = commandResult.blocks().stream().filter(HtmlData.class::isInstance)
            .map(block -> (HtmlData<?>)block).findFirst().orElse(null);
        if (dataBlock == null)
            return false;
        Map<String, Object> data = TemplateVariables.from(objectMapper, dataBlock.data());
        if (template.html().contains(CommandTemplateConstants.COMMAND_USAGE_VARIABLE)) {
            data = new LinkedHashMap<>(data);
            String alias = command.get().descriptor().lookupTriggers().getFirst().name();
            data.put(CommandTemplateConstants.COMMAND_USAGE_VARIABLE, ArbitrationPlugin.filterUsage(alias));
        }
        return worldStateCommandImageCache.renderIfSupported(command.get(), template, data, renderer).isPresent();
    }
}
