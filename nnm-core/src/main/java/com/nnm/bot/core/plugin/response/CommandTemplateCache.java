package com.nnm.bot.core.plugin.response;

import com.nnm.bot.core.channel.topology.BotTopologySnapshot;
import com.nnm.bot.core.channel.topology.BotTopologyStore;
import com.nnm.bot.core.metrics.BotMetrics;
import com.nnm.bot.core.plugin.api.CommandTemplateDTO;
import com.nnm.bot.core.plugin.api.CommandTemplateEntryDTO;
import com.nnm.bot.core.plugin.api.CommandTemplateLoader;
import com.nnm.bot.core.plugin.api.CommandTemplateProvider;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** 节点常驻的启用模板快照，查询只读内存，完整加载后一次切换。 */
@Slf4j
@Component
public class CommandTemplateCache implements CommandTemplateProvider {
    /** 数据库只在启动、模板配置提交及定时刷新时读取。 */
    @Resource
    private CommandTemplateLoader commandTemplateLoader;
    /** 群组主题随渠道拓扑变更，无需按群复制模板。 */
    @Resource
    private BotTopologyStore botTopologyStore;
    /** 可选的读取与加载指标。 */
    @Autowired(required = false)
    private MeterRegistry meterRegistry;
    private volatile Map<Key, CommandTemplateDTO> templates = Map.of();

    /** 首次加载失败时阻止使用空快照启动。后续刷新失败时不修改已发布版本。 */
    @PostConstruct
    public synchronized void refresh() {
        long start = System.nanoTime();
        BotMetrics.event(meterRegistry, "template.load");
        try {
            Map<Key, CommandTemplateDTO> loaded = new HashMap<>();
            for (CommandTemplateEntryDTO entry : commandTemplateLoader.loadActiveTemplates()) {
                Key key = new Key(entry.themeId(), entry.commandCode(), entry.scene());
                if (loaded.putIfAbsent(key, new CommandTemplateDTO(entry.code(), entry.html())) != null)
                    throw new IllegalStateException("Duplicate active template for " + key);
            }
            templates = Map.copyOf(loaded);
            log.info("已刷新本机命令模板，共 {} 份", loaded.size());
        } finally {
            BotMetrics.duration(meterRegistry, "templateLoad", System.nanoTime() - start);
        }
    }

    /** {@inheritDoc} 缺失的模板不触发回源。 */
    @Override
    public Optional<CommandTemplateDTO> find(long themeId, String commandCode, CommandTemplateScene scene) {
        BotMetrics.event(meterRegistry, "template.request");
        return Optional.ofNullable(templates.get(new Key(themeId, commandCode, scene.code())));
    }

    /** {@inheritDoc} 群组已删除时不使用原有主题。 */
    @Override
    public Optional<CommandTemplateDTO> findForGroup(long groupId, String commandCode, CommandTemplateScene scene) {
        BotTopologySnapshot.Group group = botTopologyStore.snapshot().groups().get(groupId);
        return group == null ? Optional.empty() : find(group.templateThemeId(), commandCode, scene);
    }

    /** 模板唯一身份。 */
    private record Key(long themeId, String commandCode, String scene) {
    }
}
