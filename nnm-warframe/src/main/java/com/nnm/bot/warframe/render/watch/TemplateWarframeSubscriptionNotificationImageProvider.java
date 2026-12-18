package com.nnm.bot.warframe.render.watch;

import com.nnm.bot.core.messaging.model.BotFile;
import com.nnm.bot.core.messaging.model.BotMessagePart.Image;
import com.nnm.bot.core.messaging.render.BotImageRenderer;
import com.nnm.bot.core.messaging.render.RenderedCommandImage;
import com.nnm.bot.core.plugin.api.CommandTemplateProvider;
import com.nnm.bot.warframe.constant.SubscriptionTemplateScene;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeSubscriptionNotificationImageProvider;
import jakarta.annotation.Resource;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** 将订阅通知交给群主题模板和现有命令图片渲染器。 */
@Component
public class TemplateWarframeSubscriptionNotificationImageProvider
    implements WarframeSubscriptionNotificationImageProvider {

    /** 查找当前群主题启用的订阅模板。 */
    @Resource
    private CommandTemplateProvider commandTemplateProvider;
    /** 复用有截图尺寸与素材等待预算的图片渲染器。 */
    @Resource
    private BotImageRenderer botImageRenderer;

    /** {@inheritDoc} 使用订阅通知场景，渲染异常交给发送边界处理。 */
    @Override
    public Optional<Image> render(long groupId, List<Map<String, Object>> events) {
        return commandTemplateProvider
            .findForGroup(groupId, WarframeCommandCodes.SUBSCRIBE, SubscriptionTemplateScene.NOTIFICATION)
            .map(template -> {
                RenderedCommandImage image =
                    botImageRenderer.renderHtml(template.html(), botImageRenderer.snapshot(Map.of("items", events)));
                return new Image(new BotFile("warframe-subscription.png", "image/png", image.content()));
            });
    }
}
