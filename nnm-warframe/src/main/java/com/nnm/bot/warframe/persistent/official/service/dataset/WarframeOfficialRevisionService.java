package com.nnm.bot.warframe.persistent.official.service.dataset;

import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;

/** 数据集版本推进与提交后通知共享一个写入边界。 */
public interface WarframeOfficialRevisionService {
    /** 在已持有数据集锁的事务中递增版本，仅成功提交后使缓存失效。 */
    void publishAfterCommit(WarframeOfficialDataDomain domain);
}
