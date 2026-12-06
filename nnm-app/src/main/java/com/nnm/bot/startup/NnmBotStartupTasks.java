package com.nnm.bot.startup;

import com.nnm.bot.admin.service.bot.group.BotGroupMemberSyncService;
import com.nnm.bot.core.channel.notification.store.NotificationResourceStorage;
import com.nnm.bot.core.channel.runtime.ClusterBotRuntime;
import com.nnm.bot.core.channel.topology.BotTopologyStore;
import com.nnm.bot.core.jmcomic.client.JmComicApiMirrors;
import com.nnm.bot.core.jmcomic.config.JmComicProperties;
import com.nnm.bot.warframe.persistent.curated.service.forum.ForumFileService;
import com.nnm.bot.warframe.persistent.official.service.dataset.WarframeOfficialApplyWorkService;
import com.nnm.bot.warframe.runtime.config.riven.WarframeRivenWeeklyProperties;
import com.nnm.bot.warframe.runtime.service.arbitration.WarframeArbitrationRefreshService;
import com.nnm.bot.warframe.runtime.startup.WarframeRivenStartupBackfill;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenWeeklyService;
import com.nnm.bot.warframe.runtime.service.steelincursion.WarframeSteelIncursionRefreshService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeWorldStateService;
import jakarta.annotation.Resource;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;

/** 将应用就绪时需要发起的一次性任务交给后台执行器。 */
@Component
public class NnmBotStartupTasks {
    private static final Logger LOGGER = LoggerFactory.getLogger(NnmBotStartupTasks.class);
    private static final Duration ONE_BOT_CONNECTION_GRACE_PERIOD = Duration.ofMinutes(1);
    private static final Duration JM_COMIC_INITIAL_MIRROR_CHECK_DELAY = Duration.ofSeconds(15);

    /** 启动工作共用的有界 I/O 执行器。 */
    @Resource(name = "applicationTaskExecutor")
    private AsyncTaskExecutor startupTaskExecutor;
    /** 为首次 OneBot 成员同步保留建连时间。 */
    @Resource(name = "taskScheduler")
    private TaskScheduler taskScheduler;
    /** 初始化本节点机器人拓扑。 */
    @Resource
    private BotTopologyStore botTopologyStore;
    /** 启动或接管当前节点应持有的机器人。 */
    @Resource
    private ClusterBotRuntime clusterBotRuntime;
    /** 清理机器人通知的本地附件。 */
    @Resource
    private NotificationResourceStorage notificationResourceStorage;
    /** 清理论坛的本地暂存文件。 */
    @Resource
    private ForumFileService forumFileService;
    /** 恢复可认领的官方资料审批。 */
    @Resource
    private WarframeOfficialApplyWorkService warframeOfficialApplyWorkService;
    /** 载入本节点世界状态快照。 */
    @Resource
    private WarframeWorldStateService warframeWorldStateService;
    /** 载入本节点仲裁排期。 */
    @Resource
    private WarframeArbitrationRefreshService warframeArbitrationRefreshService;
    /** 载入本节点钢铁侵袭排期。 */
    @Resource
    private WarframeSteelIncursionRefreshService warframeSteelIncursionRefreshService;
    /** 控制本节点紫卡周统计的首次加载。 */
    @Resource
    private WarframeRivenWeeklyProperties warframeRivenWeeklyProperties;
    /** 载入本节点紫卡周统计。 */
    @Resource
    private WarframeRivenWeeklyService warframeRivenWeeklyService;
    /** 提供具备 RDT Redis 与单项认领能力的紫卡启动补齐入口。 */
    @Resource
    private ObjectProvider<WarframeRivenStartupBackfill> warframeRivenStartupBackfillProvider;
    /** 补齐 OneBot 连接前的群成员变更。 */
    @Resource
    private BotGroupMemberSyncService botGroupMemberSyncService;
    /** 探活 JM 移动端镜像。 */
    @Resource
    private JmComicApiMirrors jmComicApiMirrors;
    /** JM 功能总开关。 */
    @Resource
    private JmComicProperties jmComicProperties;

    /** 提交本次应用启动的后台工作。每项失败会独立记录。 */
    @EventListener(ApplicationReadyEvent.class)
    public void submitStartupTasks() {
        submit("机器人拓扑与实例接管", () -> {
            botTopologyStore.refresh();
            clusterBotRuntime.reconcile();
        });
        submit("通知附件清理", notificationResourceStorage::deleteExpired);
        submit("论坛临时文件清理", forumFileService::cleanExpiredTemporaryFiles);
        submit("官方资料审批恢复", warframeOfficialApplyWorkService::processAvailable);
        submit("世界状态首轮采集", warframeWorldStateService::refresh);
        submit("仲裁排期检查", warframeArbitrationRefreshService::refresh);
        submit("钢铁侵袭排期检查", warframeSteelIncursionRefreshService::refresh);
        if (warframeRivenWeeklyProperties.isEnabled()) {
            submit("紫卡周统计首轮检查", warframeRivenWeeklyService::refresh);
        }
        warframeRivenStartupBackfillProvider
            .ifAvailable(startupBackfill -> submit("紫卡共享缓存缺项补齐", startupBackfill::fillMissingResults));
        if (jmComicProperties.isEnabled()) {
            submitAfter("JM 镜像首轮探活", JM_COMIC_INITIAL_MIRROR_CHECK_DELAY, jmComicApiMirrors::refresh);
        }
        submitAfter("OneBot 群成员首次同步", ONE_BOT_CONNECTION_GRACE_PERIOD,
            botGroupMemberSyncService::refreshConnectedOneBotGroups);
    }

    /**
     * 延迟提交需要等待连接或资源就绪的一次性任务。
     *
     * @param taskDescription 用于定位失败的业务名称
     * @param startupDelay 应用就绪后等待多久
     * @param startupAction 一次性业务操作
     */
    private void submitAfter(String taskDescription, Duration startupDelay, Runnable startupAction) {
        taskScheduler.schedule(() -> submit(taskDescription, startupAction),
            taskScheduler.getClock().instant().plus(startupDelay));
    }

    /**
     * 后台执行一个启动任务，隔离单项失败。
     *
     * @param taskDescription 用于定位失败的业务名称
     * @param startupAction 一次性业务操作
     */
    private void submit(String taskDescription, Runnable startupAction) {
        startupTaskExecutor.execute(() -> {
            try {
                startupAction.run();
            } catch (RuntimeException exception) {
                LOGGER.warn("应用启动后台任务失败 task={}", taskDescription, exception);
            }
        });
    }
}
