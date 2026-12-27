package com.nnm.bot.core.plugin.response;

import com.nnm.bot.core.channel.topology.BotTopologySnapshot;
import com.nnm.bot.core.channel.topology.BotTopologyStore;
import com.nnm.bot.core.metrics.BotMetrics;
import com.nnm.bot.core.plugin.api.CommandTemplateDTO;
import com.nnm.bot.core.plugin.api.CommandTemplateKeyDTO;
import com.nnm.bot.core.plugin.api.CommandTemplateLoader;
import com.nnm.bot.core.plugin.api.CommandTemplateProvider;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** 以主题为单位原子替换场景，命令查询只读取内存，不等待后台加载。 */
@Slf4j
@Component
public class CommandTemplateCache implements CommandTemplateProvider {
    /** 主题清单和单主题正文的批量查询端口。 */
    @Resource
    private CommandTemplateLoader commandTemplateLoader;
    /** 同一主题的群组共享正文。 */
    @Resource
    private BotTopologyStore botTopologyStore;
    /** 可选的本机运行指标。 */
    @Autowired(required = false)
    private MeterRegistry meterRegistry;
    private final Map<Long, Map<CommandTemplateKeyDTO, CommandTemplateDTO>> themes = new ConcurrentHashMap<>();

    /** 启动和定时检查串行装载各主题，不持有下一份全量正文。清单查询失败时保留全部旧值。 */
    @PostConstruct
    public synchronized void refresh() {
        Set<Long> active = new LinkedHashSet<>(commandTemplateLoader.activeThemeIds());
        themes.keySet().retainAll(active);
        RuntimeException firstFailure = null;
        for (long themeId : active) {
            try {
                refreshTheme(themeId);
            } catch (RuntimeException failure) {
                // 单主题加载失败不妨碍后续主题。最后仍向启动器或调度器报告本次错误。
                log.error("命令模板刷新失败，保留该主题上次的快照 themeId={}", themeId, failure);
                if (firstFailure == null) {
                    firstFailure = failure;
                }
            }
        }
        if (firstFailure != null) {
            throw firstFailure;
        }
    }

    /** 保存后和跨节点通知只读取受影响的主题。写入串行化，防止较慢的旧查询覆盖新结果。 */
    public synchronized void refreshTheme(long themeId) {
        long start = System.nanoTime();
        BotMetrics.event(meterRegistry, "template.load");
        try {
            Map<CommandTemplateKeyDTO, CommandTemplateDTO> loaded = commandTemplateLoader.loadTheme(themeId);
            if (loaded.isEmpty()) {
                themes.remove(themeId);
            } else {
                themes.put(themeId, loaded);
            }
            log.info("已刷新本机命令模板 themeId={} 数量={}", themeId, loaded.size());
        } finally {
            BotMetrics.duration(meterRegistry, "templateLoad", System.nanoTime() - start);
        }
    }

    /** {@inheritDoc} 未命中时不触发回源。 */
    @Override
    public Optional<CommandTemplateDTO> find(long themeId, String commandCode, CommandTemplateScene scene) {
        BotMetrics.event(meterRegistry, "template.request");
        return Optional.ofNullable(
            themes.getOrDefault(themeId, Map.of()).get(new CommandTemplateKeyDTO(commandCode, scene.code())));
    }

    /** {@inheritDoc} 群组已删除时不使用原有主题。 */
    @Override
    public Optional<CommandTemplateDTO> findForGroup(long groupId, String commandCode, CommandTemplateScene scene) {
        BotTopologySnapshot.Group group = botTopologyStore.snapshot().groups().get(groupId);
        return group == null ? Optional.empty() : find(group.templateThemeId(), commandCode, scene);
    }
}
