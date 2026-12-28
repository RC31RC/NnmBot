package com.nnm.bot.warframe.render.watch;

import com.nnm.bot.core.messaging.model.BotFile;
import com.nnm.bot.core.messaging.model.BotMessagePart.Image;
import com.nnm.bot.core.messaging.render.BotImageRenderer;
import com.nnm.bot.core.messaging.render.RenderedCommandImage;
import com.nnm.bot.core.plugin.api.CommandTemplateProvider;
import com.nnm.bot.warframe.constant.SubscriptionTemplateScene;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeSubscriptionNotificationImageProvider;
import com.nnm.bot.warframe.runtime.cache.worldstate.WorldStateCommandImageCache;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeWorldStateRecordEnrichmentService;
import jakarta.annotation.Resource;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** 将订阅通知交给群主题模板和现有命令图片渲染器。 */
@Component
public class TemplateWarframeSubscriptionNotificationImageProvider
    implements WarframeSubscriptionNotificationImageProvider {

    /** 仲裁精华图标与主动查询共用同一份已采纳资源。 */
    @Resource
    private WarframeWorldStateRecordEnrichmentService warframeWorldStateRecordEnrichmentService;
    /** 查找当前群主题启用的订阅模板。 */
    @Resource
    private CommandTemplateProvider commandTemplateProvider;
    /** 只复用公开事件图片，群模板选择、收件人、按钮及渠道降级仍由各群独立处理。 */
    @Resource
    private WorldStateCommandImageCache worldStateCommandImageCache;
    /** 复用有截图尺寸与素材等待预算的图片渲染器。 */
    @Resource
    private BotImageRenderer botImageRenderer;

    /** {@inheritDoc} 使用订阅通知场景，渲染异常交给发送边界处理。 */
    @Override
    public Optional<Image> render(long groupId, List<Map<String, Object>> events) {
        return commandTemplateProvider
            .findForGroup(groupId, WarframeCommandCodes.SUBSCRIBE, SubscriptionTemplateScene.NOTIFICATION)
            .map(template -> {
                Map<String, Object> variables = new LinkedHashMap<>();
                variables.put("items", events);
                if (events.stream().anyMatch(row -> row.containsKey("essenceAmount")))
                    variables.put("essenceImageUrl", warframeWorldStateRecordEnrichmentService.vitusEssenceImage());
                RenderedCommandImage image =
                    worldStateCommandImageCache.renderIfSupported(WarframeCommandCodes.SUBSCRIBE,
                        SubscriptionTemplateScene.NOTIFICATION, template, variables, botImageRenderer).orElseThrow();
                return new Image(new BotFile("warframe-subscription.png", "image/png", image.content()));
            });
    }
}
