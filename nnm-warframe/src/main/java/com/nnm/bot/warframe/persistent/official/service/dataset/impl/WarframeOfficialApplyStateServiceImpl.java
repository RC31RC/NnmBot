package com.nnm.bot.warframe.persistent.official.service.dataset.impl;

import static com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.APPLY_POLL_SECONDS;

import static com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.IMPORT_HEAD_ID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.warframe.persistent.official.constant.OfficialApprovalErrorCode;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.warframe.constant.WarframeManagementErrorCode;
import com.nnm.bot.warframe.persistent.official.config.WarframeOfficialImportProperties;
import com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.ApplyFileStatus;
import com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.ChangeType;
import com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.ImportStatus;
import com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialSnapshotParser;
import com.nnm.bot.warframe.persistent.official.parser.input.WarframeOfficialManifest;
import com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot.OfficialFilteredChangesDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot.WarframeOfficialApplyDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot.WarframeOfficialFileCategoryDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot.WarframeOfficialPreviewDTO;
import com.nnm.bot.warframe.persistent.official.pojo.entity.snapshot.WarframeOfficialApplyFile;
import com.nnm.bot.warframe.persistent.official.pojo.entity.snapshot.WarframeOfficialImportBatch;
import com.nnm.bot.warframe.persistent.official.repository.snapshot.WarframeOfficialApplyFileRepository;
import com.nnm.bot.warframe.persistent.official.repository.snapshot.WarframeOfficialFileRepository;
import com.nnm.bot.warframe.persistent.official.repository.snapshot.WarframeOfficialImportBatchRepository;
import com.nnm.bot.warframe.persistent.official.repository.snapshot.WarframeOfficialImportHeadRepository;
import com.nnm.bot.warframe.persistent.official.service.dataset.WarframeOfficialApplyStateService;
import com.nnm.bot.warframe.persistent.official.service.dataset.WarframeOfficialApprovalService;
import jakarta.annotation.Resource;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;
import com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot.OfficialFileDigestDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot.WarframeOfficialPreviewDTO.FileChangeDTO;
import com.nnm.bot.warframe.persistent.official.pojo.entity.snapshot.WarframeOfficialImportHead;

/** 审批、认领与终态只写短事务；分类入库事务由审批服务单独管理。 */
@Service
public class WarframeOfficialApplyStateServiceImpl implements WarframeOfficialApplyStateService {
    @Resource
    private WarframeOfficialImportBatchRepository warframeOfficialImportBatchRepository;
    @Resource
    private WarframeOfficialApplyFileRepository warframeOfficialApplyFileRepository;
    @Resource
    private WarframeOfficialFileRepository warframeOfficialFileRepository;
    @Resource
    private WarframeOfficialImportHeadRepository warframeOfficialImportHeadRepository;
    @Resource
    private WarframeOfficialSnapshotParser warframeOfficialSnapshotParser;
    @Resource
    private WarframeOfficialImportProperties warframeOfficialImportProperties;
    @Resource
    private ObjectMapper objectMapper;

    /**
     * 在短事务中冻结审批选择并标记批次开始采纳。
     *
     * @param batchId 待采纳批次标识。
     * @param selection 管理员确认的文件分类和记录选择。
     */
    @Override
    @Transactional
    public void freeze(String batchId, WarframeOfficialApplyDTO selection) {
        WarframeOfficialImportHead head =
            warframeOfficialImportHeadRepository.findFirstById(IMPORT_HEAD_ID).orElseThrow();
        BusinessAssert.isTrue(!warframeOfficialImportBatchRepository.existsByStatus(ImportStatus.APPLYING.name()),
            OfficialApprovalErrorCode.OTHER_APPLY_IN_PROGRESS);
        WarframeOfficialImportBatch batch = warframeOfficialImportBatchRepository.lockById(batchId).orElse(null);
        BusinessAssert.isTrue(batch != null && ImportStatus.PENDING.name().equals(batch.getStatus())
            && batch.getExpiresAt().isAfter(Instant.now()), WarframeManagementErrorCode.DATASET_PREVIEW_NOT_FOUND);
        BusinessAssert.isTrue(selection != null, WarframeManagementErrorCode.DATASET_INVALID);
        BusinessAssert.isTrue(
            batch.getParserContractVersion() == WarframeOfficialSnapshotParser.CONTRACT_VERSION
                && (batch.getProductPath() != null || Objects.equals(head.getBatchId(), batch.getBaselineId())),
            WarframeManagementErrorCode.DATASET_PREVIEW_CONFLICT);
        batch.setApplySelectionJson(write(selection));
        batch.setStatus(ImportStatus.APPLYING.name());
        batch.setApplyingAt(Instant.now());
        warframeOfficialImportBatchRepository.saveAndFlush(batch);
    }

    /**
     * 检查已选是否满足条件。
     *
     * @param selection 选项
     * @param path 路径
     * @param type 类型
     * @return 检查通过时返回 true
     */
    private static boolean selected(WarframeOfficialApplyDTO selection, String path, ChangeType type) {
        return selection.allGroups().contains(new WarframeOfficialFileCategoryDTO(path, type.name())) || selection
            .changes().stream().anyMatch(item -> path.equals(item.path()) && type.name().equals(item.changeType()));
    }

    /**
     * 按冻结选择创建文件工作项并记录剩余差异计划。
     *
     * @param batchId 已进入采纳状态的批次标识。
     * @param plan 对象存储生成的差异计划。
     */
    @Override
    @Transactional
    public void prepared(String batchId, OfficialFilteredChangesDTO plan) {
        // 冻结选择只占短准入锁；分类事务按冻结差异独立提交。
        WarframeOfficialImportHead head =
            warframeOfficialImportHeadRepository.findFirstById(IMPORT_HEAD_ID).orElseThrow();
        WarframeOfficialImportBatch batch = warframeOfficialImportBatchRepository.lockById(batchId).orElseThrow();
        if (!ImportStatus.APPLYING.name().equals(batch.getStatus()) || batch.getApplyPlanJson() != null)
            return;
        BusinessAssert.isTrue(
            batch.getParserContractVersion() == WarframeOfficialSnapshotParser.CONTRACT_VERSION
                && (batch.getProductPath() != null || Objects.equals(head.getBatchId(), batch.getBaselineId())),
            WarframeManagementErrorCode.DATASET_PREVIEW_CONFLICT);
        WarframeOfficialApplyDTO selection = read(batch.getApplySelectionJson(), WarframeOfficialApplyDTO.class);
        WarframeOfficialManifest manifest = read(batch.getManifestJson(), WarframeOfficialManifest.class);
        List<OfficialFileDigestDTO> files = warframeOfficialSnapshotParser.parseFileDigests(manifest).stream()
            .filter(file -> batch.getProductPath() == null || file.path().equals(batch.getProductPath())).toList();
        Set<String> paths = files.stream().map(file -> file.path()).collect(Collectors.toSet());
        BusinessAssert.isTrue(
            selection.changes().stream().allMatch(item -> item != null && paths.contains(item.path()))
                && selection.excluded().stream().allMatch(item -> item != null && paths.contains(item.path()))
                && selection.allGroups().stream().allMatch(item -> item != null && paths.contains(item.path())),
            OfficialApprovalErrorCode.SELECTION_FILE_INVALID);
        // 未选中的文件差异不生成工作项；已采纳 SHA 与候选相同的零差异文件也不重复入库。
        Map<String, WarframeOfficialPreviewDTO.FileChangeDTO> previews =
            read(batch.getPreviewJson(), WarframeOfficialPreviewDTO.class).files().stream()
                .collect(Collectors.toMap(WarframeOfficialPreviewDTO.FileChangeDTO::path, item -> item));
        // 把将写入的文件行先锁住，避免比较原预览后、记录各文件基线前人工写入。
        files.stream().filter(file -> {
            FileChangeDTO preview = previews.get(file.path());
            return selected(selection, file.path(), ChangeType.ADDED)
                || selected(selection, file.path(), ChangeType.CHANGED)
                || selected(selection, file.path(), ChangeType.REMOVED) || preview == null
                || preview.addedRecords() == 0 && preview.changedRecords() == 0 && preview.removedRecords() == 0
                    && !Objects.equals(preview.baselineSha256(), file.sha256());
        }).map(file -> file.path()).sorted()
            .forEach(path -> warframeOfficialFileRepository.findFirstByProductPath(path).orElseThrow(
                () -> new SystemException(OfficialApprovalErrorCode.APPLY_STATE_INCONSISTENT, "官方文件行不存在：" + path)));
        List<WarframeOfficialApplyFile> created = new ArrayList<>();
        Instant now = Instant.now();
        for (OfficialFileDigestDTO file : files) {
            String path = file.path();
            FileChangeDTO preview = previews.get(path);
            boolean explicitlySelected = selected(selection, path, ChangeType.ADDED)
                || selected(selection, path, ChangeType.CHANGED) || selected(selection, path, ChangeType.REMOVED);
            if (preview != null && !explicitlySelected && (preview.addedRecords() > 0 || preview.changedRecords() > 0
                || preview.removedRecords() > 0 || Objects.equals(preview.baselineSha256(), file.sha256())))
                continue;
            WarframeOfficialApplyFile warframeOfficialApplyFile = new WarframeOfficialApplyFile();
            warframeOfficialApplyFile.setId(UUID.randomUUID());
            warframeOfficialApplyFile.setBatchId(batchId);
            warframeOfficialApplyFile.setProductPath(path);
            warframeOfficialApplyFile.setStatus(ApplyFileStatus.READY.name());
            warframeOfficialApplyFile.setAddedDone(!selected(selection, path, ChangeType.ADDED));
            warframeOfficialApplyFile.setChangedDone(!selected(selection, path, ChangeType.CHANGED));
            warframeOfficialApplyFile.setRemovedDone(!selected(selection, path, ChangeType.REMOVED));
            warframeOfficialApplyFile.setUpdatedAt(now);
            created.add(warframeOfficialApplyFile);
        }
        warframeOfficialApplyFileRepository.saveAll(created);
        BusinessAssert.isTrue(
            plan.matchedSelections() > 0
                || plan.remainingCounts().values().stream().mapToInt(Integer::intValue).sum() == 0,
            OfficialApprovalErrorCode.SELECTION_REQUIRED);
        batch.setApplyPlanJson(write(plan));
        batch.setApplyingAt(Instant.now());
        warframeOfficialImportBatchRepository.save(batch);
    }

    /**
     * 认领一个尚未完成且当前可执行的文件工作项。
     *
     * @return 本次认领的文件；没有可执行项时返回空。
     */
    @Override
    @Transactional
    public Optional<WarframeOfficialApplyFile> claim() {
        Instant now = Instant.now();
        List<UUID> candidates = warframeOfficialApplyFileRepository.findClaimableIds(ImportStatus.APPLYING.name(),
            ApplyFileStatus.READY.name(), ApplyFileStatus.RUNNING.name(), now,
            PageRequest.of(0, warframeOfficialImportProperties.getMaxFiles()));
        for (UUID candidate : candidates) {
            Optional<WarframeOfficialApplyFile> locked = warframeOfficialApplyFileRepository.tryLockById(candidate);
            if (locked.isEmpty())
                continue;
            WarframeOfficialApplyFile job = locked.get();
            boolean ready = ApplyFileStatus.READY.name().equals(job.getStatus())
                && (job.getLeaseUntil() == null || !job.getLeaseUntil().isAfter(now));
            boolean expired = ApplyFileStatus.RUNNING.name().equals(job.getStatus()) && job.getLeaseUntil() != null
                && !job.getLeaseUntil().isAfter(now);
            if (!ready && !expired)
                continue;
            // 同一个文件续租仍持有原行；失联线程下一次提交会因旧令牌被拒绝。
            job.setOwnerToken(UUID.randomUUID());
            job.setStatus(ApplyFileStatus.RUNNING.name());
            job.setLeaseUntil(now.plus(warframeOfficialImportProperties.getApplyLeaseTtl()));
            job.setAttempts(job.getAttempts() + 1);
            job.setUpdatedAt(now);
            return Optional.of(warframeOfficialApplyFileRepository.saveAndFlush(job));
        }
        return Optional.empty();
    }

    /**
     * 记录当前文件工作项失败并释放或更新其认领状态。
     *
     * @param jobId 文件工作项标识。
     * @param owner 当前认领者的唯一令牌。
     * @param error 本次处理失败原因。
     */
    @Override
    @Transactional
    public void fail(UUID jobId, UUID owner, Exception error) {
        WarframeOfficialApplyFile job = warframeOfficialApplyFileRepository.lockById(jobId).orElseThrow();
        if (!owner.equals(job.getOwnerToken()))
            return;
        boolean terminal = error instanceof BusinessException
            || job.getAttempts() >= warframeOfficialImportProperties.getMaxApplyAttempts();
        job.setStatus(terminal ? ApplyFileStatus.FAILED.name() : ApplyFileStatus.READY.name());
        job.setOwnerToken(null);
        job.setLeaseUntil(terminal ? null : Instant.now()
            .plusSeconds(APPLY_POLL_SECONDS * job.getAttempts()));
        job.setUpdatedAt(Instant.now());
        job.setError(error.getMessage());
        warframeOfficialApplyFileRepository.save(job);
    }

    /**
     * 将差异准备失败写入批次状态，供管理端检查或重试。
     *
     * @param batchId 审批批次标识。
     * @param error 准备阶段失败原因。
     */
    @Override
    @Transactional
    public void failPreparation(String batchId, Exception error) {
        WarframeOfficialImportBatch batch = warframeOfficialImportBatchRepository.lockById(batchId).orElseThrow();
        if (ImportStatus.APPLYING.name().equals(batch.getStatus()) && batch.getApplyPlanJson() == null) {
            retainFailure(batch);
            batch.setStatus(ImportStatus.PARTIAL_FAILED.name());
            batch.setApplyError(error.getMessage());
            batch.setApplyingAt(null);
            warframeOfficialImportBatchRepository.save(batch);
        }
    }

    /**
     * 汇总文件工作项并在全部结束后提交批次终态。
     *
     * @param batchId 审批批次标识。
     */
    @Override
    @Transactional
    public void finish(String batchId) {
        WarframeOfficialImportBatch batch = warframeOfficialImportBatchRepository.lockById(batchId).orElseThrow();
        if (!ImportStatus.APPLYING.name().equals(batch.getStatus()) || batch.getApplyPlanJson() == null)
            return;
        List<WarframeOfficialApplyFile> files = warframeOfficialApplyFileRepository.findAllByBatchId(batchId);
        if (files.stream().anyMatch(job -> ApplyFileStatus.RUNNING.name().equals(job.getStatus())
            || ApplyFileStatus.READY.name().equals(job.getStatus())))
            return;
        if (files.stream().anyMatch(job -> ApplyFileStatus.FAILED.name().equals(job.getStatus()))) {
            retainFailure(batch);
            batch.setStatus(ImportStatus.PARTIAL_FAILED.name());
            batch.setApplyError(files.stream().filter(job -> ApplyFileStatus.FAILED.name().equals(job.getStatus()))
                .map(WarframeOfficialApplyFile::getError).filter(Objects::nonNull).findFirst().orElse("文件入库失败"));
        } else {
            OfficialFilteredChangesDTO plan = read(batch.getApplyPlanJson(), OfficialFilteredChangesDTO.class);
            WarframeOfficialPreviewDTO preview = read(batch.getPreviewJson(), WarframeOfficialPreviewDTO.class);
            batch.setChangeObjectKey(plan.objectKey());
            batch
                .setPreviewJson(
                    write(new WarframeOfficialPreviewDTO(preview.id(), preview.version(), preview.buildId(),
                        preview.baselineId(), ImportStatus.APPLIED.name(), preview.expiresAt(), preview.totalBytes(),
                        plan.remainingCounts().getOrDefault(ChangeType.ADDED.name(), 0),
                        plan.remainingCounts().getOrDefault(ChangeType.CHANGED.name(), 0),
                        plan.remainingCounts().getOrDefault(ChangeType.REMOVED.name(), 0), preview.unmappedPaths(),
                        preview.files().stream().map(file -> new WarframeOfficialPreviewDTO.FileChangeDTO(file.path(),
                            file.sha256(), file.bytes(), file.recordCount(), file.changeType(), file.baselineSha256(),
                            count(plan, file.path(), ChangeType.ADDED), count(plan, file.path(), ChangeType.CHANGED),
                            count(plan, file.path(), ChangeType.REMOVED))).toList(),
                        null, null)));
            batch.setStatus(ImportStatus.APPLIED.name());
            batch.setApplyError(null);
            batch.setRetryExpiresAt(null);
            if (plan.remainingCounts().values().stream().mapToInt(Integer::intValue).sum() == 0) {
                // 全批次只在最后一个文件提交之后更新指针；不占用分类事务的全局行锁。
                warframeOfficialImportHeadRepository.findFirstById(IMPORT_HEAD_ID).orElseThrow().setBatchId(batchId);
            }
        }
        batch.setApplyingAt(null);
        warframeOfficialImportBatchRepository.save(batch);
    }

    /**
     * 计算或读取数量。
     *
     * @param plan 方案
     * @param path 路径
     * @param type 类型
     * @return 符合条件的记录条数
     */
    private static int count(OfficialFilteredChangesDTO plan, String path, ChangeType type) {
        return plan.remainingFileCounts().getOrDefault(path, Map.of()).getOrDefault(type.name(), 0);
    }

    /**
     * 重新开放仍在保留期内的失败工作项，不重放已提交分类。
     *
     * @param batchId 部分采纳失败的批次标识。
     */
    @Override
    @Transactional
    public void retry(String batchId) {
        WarframeOfficialImportBatch batch = warframeOfficialImportBatchRepository.lockById(batchId).orElseThrow();
        BusinessAssert.isTrue(
            !ImportStatus.EXPIRED.name().equals(batch.getStatus()) || batch.getRetryExpiresAt() == null,
            WarframeManagementErrorCode.DATASET_RETRY_EXPIRED);
        BusinessAssert.isTrue(
            ImportStatus.PARTIAL_FAILED.name().equals(batch.getStatus()) && batch.getApplySelectionJson() != null,
            WarframeManagementErrorCode.DATASET_PREVIEW_NOT_FOUND);
        BusinessAssert.isTrue(batch.getRetryExpiresAt() != null && batch.getRetryExpiresAt().isAfter(Instant.now()),
            WarframeManagementErrorCode.DATASET_RETRY_EXPIRED);
        BusinessAssert.isTrue(!warframeOfficialImportBatchRepository.existsByStatus(ImportStatus.APPLYING.name()),
            WarframeManagementErrorCode.DATASET_REFRESH_BLOCKED);
        for (WarframeOfficialApplyFile job : warframeOfficialApplyFileRepository.findAllByBatchId(batchId)) {
            if (ApplyFileStatus.FAILED.name().equals(job.getStatus())) {
                job.setStatus(ApplyFileStatus.READY.name());
                job.setAttempts(0);
                job.setError(null);
                job.setLeaseUntil(null);
                job.setUpdatedAt(Instant.now());
                warframeOfficialApplyFileRepository.save(job);
            }
        }
        batch.setStatus(ImportStatus.APPLYING.name());
        batch.setApplyError(null);
        batch.setApplyingAt(Instant.now());
        warframeOfficialImportBatchRepository.save(batch);
    }

    /**
     * 首次失败时固定原件保留期限，避免连续人工重试无限续期。
     *
     * @param batch 首次或再次失败的批次。
     */
    private void retainFailure(WarframeOfficialImportBatch batch) {
        if (batch.getRetryExpiresAt() == null)
            batch.setRetryExpiresAt(Instant.now().plus(warframeOfficialImportProperties.getFailedRetention()));
    }

    /**
     * 在批次行锁内使失败数据过期，与人工重试互斥；运行中的文件仍可完成。
     *
     * @param batchId 需要检查的失败批次。
     */
    /**
     * 将失败批次标记为不可重试并结束原件保留流程。
     *
     * @param batchId 到达重试保留期限的批次标识。
     */
    @Override
    @Transactional
    public void expireFailure(String batchId) {
        WarframeOfficialImportBatch batch = warframeOfficialImportBatchRepository.lockById(batchId).orElseThrow();
        if (!ImportStatus.PARTIAL_FAILED.name().equals(batch.getStatus()))
            return;
        if (batch.getRetryExpiresAt() == null) {
            retainFailure(batch);
            warframeOfficialImportBatchRepository.saveAndFlush(batch);
        } else if (!batch.getRetryExpiresAt().isAfter(Instant.now())) {
            batch.setStatus(ImportStatus.EXPIRED.name());
            warframeOfficialImportBatchRepository.saveAndFlush(batch);
        }
    }

    /**
     * 读取T。
     *
     * @param json JSON
     * @param type 类型
     * @return T
     */
    private <T> T read(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException exception) {
            throw new SystemException(OfficialApprovalErrorCode.SAVED_SNAPSHOT_CORRUPTED, "官方审批快照损坏", exception);
        }
    }

    /**
     * 返回{@code write}。
     *
     * @param value 本次操作接收的值
     * @return {@code write}文本
     */
    private String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new SystemException(OfficialApprovalErrorCode.SAVED_SNAPSHOT_CORRUPTED, "无法冻结官方审批快照", exception);
        }
    }
}
