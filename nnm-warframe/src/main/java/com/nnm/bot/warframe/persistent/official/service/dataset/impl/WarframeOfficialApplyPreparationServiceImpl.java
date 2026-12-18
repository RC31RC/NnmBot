package com.nnm.bot.warframe.persistent.official.service.dataset.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.warframe.persistent.official.constant.OfficialApprovalErrorCode;
import com.nnm.bot.warframe.persistent.official.config.WarframeOfficialImportProperties;
import com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants;
import com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.ImportStatus;
import com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot.WarframeOfficialApplyDTO;
import com.nnm.bot.warframe.persistent.official.repository.snapshot.WarframeOfficialImportBatchRepository;
import com.nnm.bot.warframe.persistent.official.service.dataset.WarframeOfficialApplyPreparationService;
import com.nnm.bot.warframe.persistent.official.service.dataset.WarframeOfficialApplyStateService;
import com.nnm.bot.warframe.storage.WarframeOfficialSnapshotStore;
import io.github.rdt.lock.DistributedLockManager;
import io.github.rdt.lock.LockKey;
import io.github.rdt.lock.RdtLock;
import jakarta.annotation.Resource;
import java.nio.file.Files;
import org.springframework.stereotype.Service;
import com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot.OfficialFilteredChangesDTO;
import com.nnm.bot.warframe.persistent.official.pojo.entity.snapshot.WarframeOfficialImportBatch;

/** 准备阶段访问对象存储，不在数据库事务里执行网络 IO。 */
@Service
public class WarframeOfficialApplyPreparationServiceImpl implements WarframeOfficialApplyPreparationService {
    @Resource
    private DistributedLockManager distributedLockManager;
    @Resource
    private WarframeOfficialImportBatchRepository warframeOfficialImportBatchRepository;
    @Resource
    private WarframeOfficialApplyStateService warframeOfficialApplyStateService;
    @Resource
    private WarframeOfficialSnapshotStore warframeOfficialSnapshotStore;
    @Resource
    private WarframeOfficialImportProperties warframeOfficialImportProperties;
    @Resource
    private ObjectMapper objectMapper;

    /**
     * 在对象存储阶段生成冻结选择对应的差异计划。
     *
     * @param batchId 待准备的审批批次标识。
     */
    @Override
    @RdtLock
    public void prepare(String batchId) {
        distributedLockManager.lock(LockKey.forOperation(OfficialDataConstants.class,
            OfficialDataConstants.LockPurpose.PREPARATION.key(), batchId));
        WarframeOfficialImportBatch batch = warframeOfficialImportBatchRepository.findById(batchId).orElse(null);
        if (batch == null || !ImportStatus.APPLYING.name().equals(batch.getStatus())
            || batch.getApplyPlanJson() != null)
            return;
        String nextKey = WarframeOfficialSnapshotStore.nextChangesKey(batchId);
        try {
            Files.createDirectories(warframeOfficialImportProperties.getStagingDirectory());
            WarframeOfficialApplyDTO selection =
                objectMapper.readValue(batch.getApplySelectionJson(), WarframeOfficialApplyDTO.class);
            OfficialFilteredChangesDTO plan = warframeOfficialSnapshotStore.filterChanges(batch.getChangeObjectKey(),
                nextKey, selection, warframeOfficialImportProperties.getStagingDirectory());
            warframeOfficialApplyStateService.prepared(batchId, plan);
        } catch (IllegalArgumentException | BusinessException exception) {
            try {
                warframeOfficialSnapshotStore.deleteChanges(nextKey);
            } catch (RuntimeException cleanup) {
                exception.addSuppressed(cleanup);
            }
            warframeOfficialApplyStateService.failPreparation(batchId, exception);
        } catch (Exception exception) {
            // 数据库提交结果未知时只在确认批次没有引用新对象后才回收。
            WarframeOfficialImportBatch current = warframeOfficialImportBatchRepository.findById(batchId).orElse(null);
            if (current == null || current.getApplyPlanJson() == null)
                warframeOfficialSnapshotStore.deleteChanges(nextKey);
            throw new SystemException(OfficialApprovalErrorCode.PREPARATION_RETRYABLE, "官方审批准备未完成，可重新认领", exception);
        }
    }
}
