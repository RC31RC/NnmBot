package com.nnm.bot.warframe.persistent.official.service.dataset.impl;

import static com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.APPLY_POLL_SECONDS;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.task.service.TaskProgressReporter;
import com.nnm.bot.warframe.persistent.official.config.WarframeOfficialImportProperties;
import com.nnm.bot.warframe.persistent.official.constant.OfficialApprovalErrorCode;
import com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.ApplyFileStatus;
import com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.ChangeType;
import com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.ImportStage;
import com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.ImportStatus;
import com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialRecordSource;
import com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialSnapshotParser;
import com.nnm.bot.warframe.persistent.official.parser.input.WarframeOfficialManifest;
import com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot.OfficialFilteredChangesDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot.WarframeOfficialApplyDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot.WarframeOfficialApplyFileDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot.WarframeOfficialPreviewDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot.WarframeOfficialSnapshotDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot.WarframeOfficialVersionDTO;
import com.nnm.bot.warframe.persistent.official.pojo.entity.snapshot.WarframeOfficialApplyFile;
import com.nnm.bot.warframe.persistent.official.repository.snapshot.WarframeOfficialApplyFileRepository;
import com.nnm.bot.warframe.persistent.official.repository.snapshot.WarframeOfficialImportBatchRepository;
import com.nnm.bot.warframe.persistent.official.service.dataset.WarframeOfficialApplyPreparationService;
import com.nnm.bot.warframe.persistent.official.service.dataset.WarframeOfficialApplyStateService;
import com.nnm.bot.warframe.persistent.official.service.dataset.WarframeOfficialApplyWorkService;
import com.nnm.bot.warframe.persistent.official.service.dataset.WarframeOfficialApprovalService;
import com.nnm.bot.warframe.persistent.official.service.dataset.WarframeOfficialImportService;
import com.nnm.bot.warframe.storage.WarframeOfficialSnapshotStore;
import jakarta.annotation.Resource;
import java.util.concurrent.TimeUnit;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import com.nnm.bot.warframe.persistent.official.parser.input.WarframeOfficialManifest.FileEntry;
import com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot.OfficialFileDigestDTO;
import com.nnm.bot.warframe.persistent.official.pojo.entity.snapshot.WarframeOfficialImportBatch;
import java.util.Optional;

/** 每个实例仅处理一个文件；数据库认领允许多实例并行处理不同文件。 */
@Slf4j
@Service
public class WarframeOfficialApplyWorkServiceImpl implements WarframeOfficialApplyWorkService {
    @Resource
    private WarframeOfficialApplyStateService warframeOfficialApplyStateService;
    @Resource
    private WarframeOfficialApplyPreparationService warframeOfficialApplyPreparationService;
    @Resource
    private WarframeOfficialApprovalService warframeOfficialApprovalService;
    @Resource
    private WarframeOfficialImportService warframeOfficialImportService;
    @Resource
    private WarframeOfficialImportBatchRepository warframeOfficialImportBatchRepository;
    @Resource
    private WarframeOfficialApplyFileRepository warframeOfficialApplyFileRepository;
    @Resource
    private WarframeOfficialSnapshotParser warframeOfficialSnapshotParser;
    @Resource
    private WarframeOfficialSnapshotStore warframeOfficialSnapshotStore;
    @Resource
    private WarframeOfficialImportProperties warframeOfficialImportProperties;
    @Resource
    private ObjectMapper objectMapper;
    private final AtomicBoolean running = new AtomicBoolean();

    /**
     * 将审批选择交由状态服务校验并冻结。
     *
     * @param batchId 待采纳批次标识。
     * @param selection 管理员确认的分类和记录选择。
     */
    @Override
    public void freeze(String batchId, WarframeOfficialApplyDTO selection) {
        warframeOfficialApplyStateService.freeze(batchId, selection);
    }

    /** 按本实例串行耗尽当前可认领文件，其他实例仍可并行处理不同文件。 */
    @Override
    public void processAvailable() {
        if (!running.compareAndSet(false, true))
            return;
        try {
            work:
            while (!Thread.currentThread().isInterrupted()) {
                for (WarframeOfficialImportBatch batch : warframeOfficialImportBatchRepository
                    .findAllByStatusAndApplyPlanJsonIsNullOrderByCreatedAtAsc(ImportStatus.APPLYING.name())) {
                    try {
                        warframeOfficialApplyPreparationService.prepare(batch.getId());
                    } catch (RuntimeException exception) {
                        log.warn("官方批次 {} 准备失败，下一轮重试", batch.getId(), exception);
                        return;
                    }
                    continue work;
                }
                Optional<WarframeOfficialApplyFile> claim = warframeOfficialApplyStateService.claim();
                if (claim.isEmpty()) {
                    // 纯零差异审批无需文件工作项；断电后最后一个 DONE 的批次也在这里收尾。
                    warframeOfficialImportBatchRepository
                        .findAllByStatusOrderByCreatedAtDesc(ImportStatus.APPLYING.name())
                        .forEach(batch -> warframeOfficialApplyStateService.finish(batch.getId()));
                    return;
                }
                WarframeOfficialApplyFile warframeOfficialApplyFile = claim.get();
                try {
                    processFile(warframeOfficialApplyFile);
                } catch (Exception exception) {
                    log.warn("官方文件 {} 入库未完成", warframeOfficialApplyFile.getProductPath(), exception);
                    warframeOfficialApplyStateService.fail(warframeOfficialApplyFile.getId(),
                        warframeOfficialApplyFile.getOwnerToken(), exception);
                } finally {
                    warframeOfficialApplyStateService.finish(warframeOfficialApplyFile.getBatchId());
                }
            }
        } finally {
            running.set(false);
        }
    }

    /**
     * 处理{@code process}文件相关状态。
     *
     * @param job 作业
     * @throws Exception 底层操作失败且无法在本层恢复
     */
    private void processFile(WarframeOfficialApplyFile job) throws Exception {
        WarframeOfficialImportBatch batch =
            warframeOfficialImportBatchRepository.findById(job.getBatchId()).orElseThrow();
        WarframeOfficialApplyDTO selection =
            objectMapper.readValue(batch.getApplySelectionJson(), WarframeOfficialApplyDTO.class);
        OfficialFilteredChangesDTO plan =
            objectMapper.readValue(batch.getApplyPlanJson(), OfficialFilteredChangesDTO.class);
        WarframeOfficialManifest manifest =
            objectMapper.readValue(batch.getManifestJson(), WarframeOfficialManifest.class);
        OfficialFileDigestDTO file = warframeOfficialSnapshotParser.parseFileDigests(manifest).stream()
            .filter(item -> item.path().equals(job.getProductPath())).findFirst().orElseThrow();
        Files.createDirectories(warframeOfficialImportProperties.getStagingDirectory());
        try (WarframeOfficialSnapshotDTO warframeOfficialSnapshot = new WarframeOfficialSnapshotDTO(
            new WarframeOfficialVersionDTO(batch.getSourceRef(), batch.getCommitSha()), manifest,
            Files.createTempDirectory(warframeOfficialImportProperties.getStagingDirectory(), "approval-file-"))) {
            WarframeOfficialRecordSource warframeOfficialRecordSource = consumer -> {
            };
            if (!job.isAddedDone() || !job.isChangedDone() || !job.isRemovedDone()) {
                FileEntry fileEntry =
                    manifest.files().stream().filter(item -> item.path().equals(file.path())).findFirst().orElseThrow();
                warframeOfficialSnapshotStore.restore(fileEntry,
                    warframeOfficialSnapshot.directory().resolve(fileEntry.path()));
                warframeOfficialRecordSource = warframeOfficialSnapshotParser
                    .recordSource(warframeOfficialSnapshot.directory(), Set.of(file.path()));
            }
            // 原始差异在事务外读取；恢复时重新读取同一份冻结预览。
            Map<ChangeType, Set<String>> approvedKeys =
                warframeOfficialSnapshotStore.approvedKeys(batch.getChangeObjectKey(), file.path(), selection);
            boolean done = false;
            while (!done) {
                done = warframeOfficialApprovalService.applyNextCategory(job.getId(), job.getOwnerToken(),
                    warframeOfficialRecordSource, file, plan, approvedKeys);
            }
        }
    }

    /**
     * 等待并报告当前批次采纳进度，管理任务仅用于前端进度回显。
     *
     * @param batchId 审批批次标识。
     * @param reporter 管理端任务进度接收器。
     * @return 批次完成或失败后的预览状态。
     */
    @Override
    public WarframeOfficialPreviewDTO await(String batchId, TaskProgressReporter reporter) {
        while (true) {
            WarframeOfficialImportBatch batch = warframeOfficialImportBatchRepository.findById(batchId).orElseThrow();
            if (!ImportStatus.APPLYING.name().equals(batch.getStatus())) {
                if (ImportStatus.PARTIAL_FAILED.name().equals(batch.getStatus()))
                    throw new BusinessException(OfficialApprovalErrorCode.PARTIAL_APPLY_FAILED);
                return warframeOfficialImportService.preview(batchId);
            }
            List<WarframeOfficialApplyFile> files = warframeOfficialApplyFileRepository.findAllByBatchId(batchId);
            reporter.report(ImportStage.APPLYING.name(),
                "已入库 " + files.stream().filter(item -> ApplyFileStatus.DONE.name().equals(item.getStatus())).count()
                    + "/" + files.size() + " 个文件",
                files.stream().filter(item -> ApplyFileStatus.DONE.name().equals(item.getStatus())).count(),
                files.size());
            try {
                TimeUnit.SECONDS.sleep(APPLY_POLL_SECONDS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new SystemException(OfficialApprovalErrorCode.APPLY_WAIT_INTERRUPTED, "等待审批完成时被中断；数据库工作项仍可继续处理",
                    exception);
            }
        }
    }

    /**
     * 查询批次中各文件的认领和分类提交状态。
     *
     * @param batchId 审批批次标识。
     * @return 按文件排列的采纳进度。
     */
    @Override
    public List<WarframeOfficialApplyFileDTO> files(String batchId) {
        warframeOfficialImportBatchRepository.findById(batchId).orElseThrow();
        return warframeOfficialApplyFileRepository.findAllByBatchId(batchId).stream()
            .map(job -> new WarframeOfficialApplyFileDTO(job.getProductPath(), job.getStatus(), job.isAddedDone(),
                job.isChangedDone(), job.isRemovedDone(), job.getAttempts(), job.getError()))
            .sorted(java.util.Comparator.comparing(WarframeOfficialApplyFileDTO::path)).toList();
    }

    /**
     * 重试批次中尚未成功的文件工作项。
     *
     * @param batchId 部分采纳失败的批次标识。
     */
    @Override
    public void retry(String batchId) {
        warframeOfficialApplyStateService.retry(batchId);
    }
}
