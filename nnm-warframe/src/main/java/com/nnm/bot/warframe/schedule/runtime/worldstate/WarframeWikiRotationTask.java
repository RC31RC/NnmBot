package com.nnm.bot.warframe.schedule.runtime.worldstate;

import com.nnm.bot.warframe.runtime.client.worldstate.WarframeRotationWikiSource;
import jakarta.annotation.Resource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 补充每个实例的只读周报快照，不占用命令处理线程。 */
@Component
public class WarframeWikiRotationTask {
    /** 同轮失败保留上次有效结果。 */
    @Resource
    private WarframeRotationWikiSource source;

    /** 启动后错峰补齐，随后定期查找迟到或修正的报告。 */
    @Scheduled(scheduler = "refreshScheduler", initialDelayString = "${warframe.pull.rotation-wiki.initial-delay:30s}",
        fixedDelayString = "${warframe.pull.rotation-wiki.interval:5m}")
    public void refresh() {
        source.refresh();
    }
}
