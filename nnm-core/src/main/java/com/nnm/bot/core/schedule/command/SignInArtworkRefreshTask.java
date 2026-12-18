package com.nnm.bot.core.schedule.command;

import com.nnm.bot.core.group.provider.SignInCardProvider;
import jakarta.annotation.Resource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 每个实例在后台补充签到图片。 */
@Component
public class SignInArtworkRefreshTask {
    /** 当前实例共享的签到图文。 */
    @Resource
    private SignInCardProvider signInCardProvider;

    /** 仅刷新小批量作品，保留仍可用的缓存。 */
    @Scheduled(scheduler = "refreshScheduler", fixedDelayString = "1m")
    public void refresh() {
        signInCardProvider.refreshArtwork();
    }
}
