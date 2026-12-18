package com.nnm.bot.warframe.persistent.curated.service.dataset.impl;

import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.common.transaction.AfterCommitExecutor;
import com.nnm.bot.warframe.constant.WarframeCacheErrorCode;
import com.nnm.bot.warframe.constant.WarframeDatasetCacheNames;
import com.nnm.bot.warframe.mq.message.dataset.DatasetRevisionDTO;
import com.nnm.bot.warframe.mq.message.persistent.curated.reference.WarframeCommunityDatasetInvalidationMessage;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeCommunityDataset;
import com.nnm.bot.warframe.persistent.curated.pojo.entity.reference.WarframeCommunityDatasetLock;
import com.nnm.bot.warframe.persistent.curated.repository.reference.WarframeCommunityDatasetLockRepository;
import com.nnm.bot.warframe.persistent.curated.service.dataset.WarframeCommunityRevisionService;
import com.nnm.bot.warframe.runtime.cache.dataset.WarframeDatasetCache;
import io.github.rdt.queue.RdtMessageSendManager;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** 社区表分别推进版本，不再清空官方名称、图片等无关缓存。 */
@Service
@Slf4j
public class WarframeCommunityRevisionServiceImpl implements WarframeCommunityRevisionService {
    @Resource
    private WarframeCommunityDatasetLockRepository warframeCommunityDatasetLockRepository;
    @Resource
    private WarframeDatasetCache warframeDatasetCache;
    @Resource
    private RdtMessageSendManager rdtMessageSendManager;
    @Resource
    private AfterCommitExecutor afterCommitExecutor;

    /**
     * 持有社区数据集锁的业务事务内递增版本，成功提交后广播。
     *
     * @param dataset 实际变更的社区数据集。
     */
    @Override
    public void invalidateAfterCommit(WarframeCommunityDataset dataset) {
        WarframeCommunityDatasetLock warframeCommunityDatasetLock =
            warframeCommunityDatasetLockRepository.findByDataset(dataset.code()).orElseThrow(
                () -> new SystemException(WarframeCacheErrorCode.DATASET_VERSION_MISSING, "数据集版本锁行未初始化，请执行本轮 SQL"));
        warframeCommunityDatasetLock
            .setDataRevision(Math.incrementExact(warframeCommunityDatasetLock.getDataRevision()));
        warframeCommunityDatasetLockRepository.save(warframeCommunityDatasetLock);
        afterCommitExecutor.executeOnce(WarframeDatasetCacheNames.community(dataset), () -> {
            DatasetRevisionDTO change = new DatasetRevisionDTO(WarframeDatasetCacheNames.community(dataset),
                warframeCommunityDatasetLock.getDataRevision());
            warframeDatasetCache.observe(change.dataset(), change.revision());
            try {
                rdtMessageSendManager.send(new WarframeCommunityDatasetInvalidationMessage(change));
            } catch (RuntimeException exception) {
                log.warn("社区数据已提交，版本广播失败 dataset={} revision={}", change.dataset(), change.revision(), exception);
            }
        });
    }
}
