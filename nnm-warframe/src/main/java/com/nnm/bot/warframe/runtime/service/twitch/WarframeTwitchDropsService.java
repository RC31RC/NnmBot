package com.nnm.bot.warframe.runtime.service.twitch;

import com.nnm.bot.warframe.runtime.pojo.dto.twitch.WarframeTwitchDropsSnapshotDTO;
import java.util.Optional;

/** 按需查询 Warframe 的公开 Twitch 掉宝目录。 */
public interface WarframeTwitchDropsService {
    /**
     * 在请求额度允许时查询上游，失败或额度耗尽时复用仍有效的共享快照。
     *
     * @return 去除已结束活动的目录，空返回表示当前无有效快照
     */
    Optional<WarframeTwitchDropsSnapshotDTO> query();
}
