package com.nnm.bot.warframe.persistent.official.service.dataset.impl;

import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.common.transaction.AfterCommitExecutor;
import com.nnm.bot.warframe.constant.WarframeCacheErrorCode;
import com.nnm.bot.warframe.constant.WarframeDatasetCacheNames;
import com.nnm.bot.warframe.mq.message.dataset.DatasetRevisionDTO;
import com.nnm.bot.warframe.mq.message.persistent.official.dataset.WarframeOfficialDatasetInvalidationMessage;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.entity.snapshot.WarframeOfficialFile;
import com.nnm.bot.warframe.persistent.official.repository.snapshot.WarframeOfficialFileRepository;
import com.nnm.bot.warframe.persistent.official.service.dataset.WarframeOfficialRevisionService;
import com.nnm.bot.warframe.runtime.cache.dataset.WarframeDatasetCache;
import io.github.rdt.queue.RdtMessageSendManager;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** 业务写入与版本递增同事务，提交后只通知对应数据集，不同步重读业务数据。 */
@Service
@Slf4j
public class WarframeOfficialRevisionServiceImpl implements WarframeOfficialRevisionService {
    @Resource
    private AfterCommitExecutor afterCommitExecutor;
    @Resource
    private WarframeOfficialFileRepository warframeOfficialFileRepository;
    @Resource
    private WarframeDatasetCache warframeDatasetCache;
    @Resource
    private RdtMessageSendManager rdtMessageSendManager;

    /**
     * 在当前持有文件锁的写事务中推进版本；回滚不改变缓存，广播失败不误报业务失败。
     *
     * @param domain 实际发生业务内容变化的 JSON 领域。
     */
    @Override
    public void publishAfterCommit(WarframeOfficialDataDomain domain) {
        WarframeOfficialFile file =
            warframeOfficialFileRepository.findFirstByProductPath(domain.productPath()).orElseThrow(
                () -> new SystemException(WarframeCacheErrorCode.DATASET_VERSION_MISSING, "数据集版本锁行未初始化，请执行本轮 SQL"));
        file.setDataRevision(Math.incrementExact(file.getDataRevision()));
        warframeOfficialFileRepository.save(file);
        afterCommitExecutor.executeOnce(WarframeDatasetCacheNames.official(domain), () -> {
            DatasetRevisionDTO change =
                new DatasetRevisionDTO(WarframeDatasetCacheNames.official(domain), file.getDataRevision());
            warframeDatasetCache.observe(change.dataset(), change.revision());
            try {
                rdtMessageSendManager.send(new WarframeOfficialDatasetInvalidationMessage(change));
            } catch (RuntimeException exception) {
                // 不轮询数据库补偿通知；其他实例按缓存自身的过期策略重新加载。
                log.warn("官方数据已提交，版本广播失败 dataset={} revision={}", change.dataset(), change.revision(), exception);
            }
        });
    }
}
