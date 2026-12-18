package com.nnm.bot.warframe.persistent.curated.service.dataset;

import com.nnm.bot.warframe.persistent.curated.constant.WarframeCommunityDataset;

/** 数据集版本推进与提交后通知共享一个写入边界。 */
public interface WarframeCommunityRevisionService {
    /** 在已持有数据集锁的事务中递增版本，仅成功提交后使缓存失效。 */
    void invalidateAfterCommit(WarframeCommunityDataset dataset);
}
