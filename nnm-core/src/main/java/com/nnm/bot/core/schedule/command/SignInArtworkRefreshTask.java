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

    /** 空池失败后最多等待 30 秒。满池、在途或退避中的实例只检查本地状态。 */
    @Scheduled(scheduler = "refreshScheduler", fixedDelayString = "30s")
    public void refresh() {
        signInCardProvider.requestRefill();
    }
}
