package com.nnm.bot.warframe.persistent.official.service.dataset.impl;

import com.nnm.bot.warframe.persistent.official.constant.OfficialApprovalErrorCode;
import static com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.ACTIVE_REFRESH_PREFIX;
import static com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.ALL_SCOPE;
import static com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.APPLY_TASK_PREFIX;
import static com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.REFRESH_ALL_TASK_PREFIX;
import static com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.REFRESH_PERMISSION;
import static com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.REFRESH_TASK_PREFIX;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.core.task.constant.TaskConstants.AdminTaskStatus;
import com.nnm.bot.core.task.pojo.dto.AdminTaskDTO;
import com.nnm.bot.core.task.service.AdminTaskService;
import com.nnm.bot.core.task.pojo.dto.AdminTaskSubmissionDTO;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.warframe.constant.WarframeManagementErrorCode;
import com.nnm.bot.warframe.persistent.official.config.WarframeOfficialImportProperties;
import com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.ImportStatus;
import com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialSnapshotParser;
import com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot.WarframeOfficialApplyDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot.WarframeOfficialRefreshConflictDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot.WarframeOfficialVersionDTO;
import com.nnm.bot.warframe.persistent.official.pojo.entity.snapshot.WarframeOfficialImportBatch;
import com.nnm.bot.warframe.persistent.official.repository.snapshot.WarframeOfficialImportBatchRepository;
import com.nnm.bot.warframe.persistent.official.service.dataset.WarframeOfficialApplyWorkService;
import com.nnm.bot.warframe.persistent.official.service.dataset.WarframeOfficialImportService;
import com.nnm.bot.warframe.persistent.official.service.dataset.WarframeOfficialRefreshAdmissionService;
import com.nnm.bot.warframe.persistent.official.service.dataset.WarframeOfficialRetentionService;
import io.github.rdt.state.SharedStateStore;
import jakarta.annotation.Resource;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot.WarframeOfficialConflictBatchDTO;

/** 数据库预览与 Redis 活动任务分别查询，写入入口在同一个分布式准入锁内复核。 */
@Service
public class WarframeOfficialRefreshAdmissionServiceImpl implements WarframeOfficialRefreshAdmissionService {

    @Resource
    private WarframeOfficialRefreshCoordination warframeOfficialRefreshCoordination;
    @Resource
    private WarframeOfficialImportBatchRepository warframeOfficialImportBatchRepository;
    @Resource
    private WarframeOfficialSnapshotParser warframeOfficialSnapshotParser;
    @Resource
    private WarframeOfficialImportService warframeOfficialImportService;
    @Resource
    private WarframeOfficialApplyWorkService warframeOfficialApplyWorkService;
    @Resource
    private WarframeOfficialRetentionService warframeOfficialRetentionService;
    @Resource
    private WarframeOfficialImportProperties warframeOfficialImportProperties;
    @Resource
    private SharedStateStore sharedStateStore;
    @Resource
    private AdminTaskService adminTaskService;

    /**
     * 查询当前路径及全量操作的有效预览和真实运行任务。
     *
     * @param productPath 单文件路径；全量为 null。
     * @return 影响这次刷新的任务和待审核预览。
     */
    @Override
    public WarframeOfficialRefreshConflictDTO conflicts(String productPath) {
        validate(productPath);
        List<WarframeOfficialRefreshConflictDTO.TaskDTO> running = new ArrayList<>();
        active(ALL_SCOPE).ifPresent(running::add);
        if (productPath == null) {
            warframeOfficialSnapshotParser.supportedPaths().stream().sorted()
                .forEach(path -> active(path).ifPresent(running::add));
        } else {
            active(productPath).ifPresent(running::add);
        }
        Instant now = Instant.now();
        List<WarframeOfficialConflictBatchDTO> all = warframeOfficialImportBatchRepository
            .findAllProjectedByStatusIn(
                List.of(ImportStatus.APPLYING.name(), ImportStatus.PENDING.name(), ImportStatus.PARTIAL_FAILED.name()))
            .stream()
            .filter(batch -> ImportStatus.APPLYING.name().equals(batch.getStatus())
                || ImportStatus.PENDING.name().equals(batch.getStatus()) && batch.getExpiresAt().isAfter(now)
                || ImportStatus.PARTIAL_FAILED.name().equals(batch.getStatus())
                    && (batch.getRetryExpiresAt() == null || batch.getRetryExpiresAt().isAfter(now)))
            .toList();
        // 即使预览已到期，正在排队／执行的采纳也必须阻止新的刷新。
        all.forEach(
            batch -> adminTaskService.findActive(APPLY_TASK_PREFIX + batch.getId()).flatMap(adminTaskService::find)
                .ifPresent(event -> running.add(new WarframeOfficialRefreshConflictDTO.TaskDTO(event.taskId(),
                    batch.getProductPath(), batch.getSourceRef(), "APPLY", event.status().name(), event.updatedAt()))));
        List<WarframeOfficialRefreshConflictDTO.PreviewDTO> previews = all.stream()
            .filter(batch -> (ImportStatus.APPLYING.name().equals(batch.getStatus())
                || ImportStatus.PARTIAL_FAILED.name().equals(batch.getStatus())
                    && (batch.getRetryExpiresAt() == null || batch.getRetryExpiresAt().isAfter(now))
                || ImportStatus.PENDING.name().equals(batch.getStatus()) && batch.getExpiresAt().isAfter(now))
                && (productPath == null || batch.getProductPath() == null
                    || productPath.equals(batch.getProductPath())))
            .map(batch -> new WarframeOfficialRefreshConflictDTO.PreviewDTO(batch.getId(), batch.getProductPath(),
                batch.getSourceRef(), batch.getStatus(), batch.getCreatedAt(), batch.getExpiresAt()))
            .toList();
        return new WarframeOfficialRefreshConflictDTO(running, previews);
    }

    /**
     * 原子检查冲突并提交任务；相同文件不同 tag 也不能并行。
     *
     * @param ref 用户选择的数据 tag。
     * @param productPath 单文件路径；全量为 null。
     * @return 已登记的后台任务。
     */
    @Override
    public AdminTaskSubmissionDTO submit(String ref, String productPath) {
        String selectedRef = selectedRef(ref);
        return warframeOfficialRefreshCoordination.reserve(() -> create(selectedRef, productPath, false));
    }

    /**
     * 只丢弃此次刷新实际覆盖到的预览，保留其他单文件待审预览。
     *
     * @param ref 用户选择的数据 tag。
     * @param productPath 单文件路径；全量为 null。
     * @return 已登记的后台任务。
     */
    @Override
    public AdminTaskSubmissionDTO discardAndSubmit(String ref, String productPath) {
        String selectedRef = selectedRef(ref);
        return warframeOfficialRefreshCoordination.reserve(() -> create(selectedRef, productPath, true));
    }

    /**
     * 在刷新相同的准入锁中登记采纳，重复提交同一批次复用活动任务。
     *
     * @param id 待审批次标识。
     * @param selection 本轮审核的选择。
     * @return 后台采纳任务。
     */
    @Override
    public AdminTaskSubmissionDTO submitApply(String id, WarframeOfficialApplyDTO selection) {
        BusinessAssert.isTrue(CharSequenceUtil.isNotBlank(id) && selection != null,
            WarframeManagementErrorCode.DATASET_INVALID);
        return warframeOfficialRefreshCoordination.reserve(() -> {
            String type = APPLY_TASK_PREFIX + id;
            Optional<UUID> existing = adminTaskService.findActive(type);
            if (existing.isPresent())
                return new AdminTaskSubmissionDTO(existing.get(), type);
            WarframeOfficialImportBatch batch = warframeOfficialImportBatchRepository.findById(id).orElse(null);
            BusinessAssert.isTrue(
                batch != null && ImportStatus.PENDING.name().equals(batch.getStatus())
                    && batch.getExpiresAt().isAfter(Instant.now()),
                WarframeManagementErrorCode.DATASET_PREVIEW_NOT_FOUND);
            BusinessAssert.isTrue(conflicts(null).tasks().isEmpty(), OfficialApprovalErrorCode.REFRESH_BUSY);
            warframeOfficialApplyWorkService.freeze(id, selection);
            AdminTaskSubmissionDTO submitted = adminTaskService.submit(type, REFRESH_PERMISSION,
                reporter -> warframeOfficialApplyWorkService.await(id, reporter));
            return submitted;
        });
    }

    /**
     * 重新提交同一批次尚未完成的采纳工作。
     *
     * @param id 部分采纳失败的预览批次标识。
     * @return 管理端用于跟踪采纳进度的任务提交结果。
     */
    @Override
    public AdminTaskSubmissionDTO retryApply(String id) {
        return warframeOfficialRefreshCoordination.reserve(() -> {
            warframeOfficialApplyWorkService.retry(id);
            return adminTaskService.submit(APPLY_TASK_PREFIX + id, REFRESH_PERMISSION,
                reporter -> warframeOfficialApplyWorkService.await(id, reporter));
        });
    }

    /**
     * 返回选定的版本引用。
     *
     * @param ref {@code ref}
     * @return 选定的版本引用文本
     */
    private String selectedRef(String ref) {
        if (CharSequenceUtil.isNotBlank(ref))
            return ref;
        List<WarframeOfficialVersionDTO> versions = warframeOfficialImportService.versions();
        BusinessAssert.notEmpty(versions, WarframeManagementErrorCode.DATASET_VERSION_INVALID);
        return versions.getFirst().ref();
    }

    /**
     * 创建后台任务提交。
     *
     * @param ref {@code ref}
     * @param productPath 商品路径
     * @param discard {@code discard}
     * @return 后台任务提交
     */
    private AdminTaskSubmissionDTO create(String ref, String productPath, boolean discard) {
        WarframeOfficialRefreshConflictDTO conflict = conflicts(productPath);
        BusinessAssert.isTrue(conflict.tasks().isEmpty(), OfficialApprovalErrorCode.REFRESH_BUSY);
        if (discard) {
            BusinessAssert.isTrue(!warframeOfficialImportBatchRepository.existsByStatus(ImportStatus.APPLYING.name()),
                OfficialApprovalErrorCode.DISCARD_WHILE_APPLYING);
            warframeOfficialRetentionService.archiveBatches(
                conflict.previews().stream().map(WarframeOfficialRefreshConflictDTO.PreviewDTO::id).toList());
        } else {
            BusinessAssert.isTrue(conflict.previews().isEmpty(), OfficialApprovalErrorCode.PREVIEW_REQUIRES_REVIEW);
        }
        String taskType =
            productPath == null ? REFRESH_ALL_TASK_PREFIX + ref : REFRESH_TASK_PREFIX + ref + ":" + productPath;
        AdminTaskSubmissionDTO submitted = adminTaskService.submit(taskType, REFRESH_PERMISSION,
            reporter -> productPath == null ? warframeOfficialImportService.refreshAll(ref, reporter)
                : warframeOfficialImportService.refresh(ref, productPath, reporter));
        sharedStateStore.put(ACTIVE_REFRESH_PREFIX + (productPath == null ? ALL_SCOPE : productPath),
            submitted.taskId(), warframeOfficialImportProperties.getActiveTaskRetention());
        return submitted;
    }

    /**
     * 返回有效。
     *
     * @param scope 作用域
     * @return 匹配到的结果，找不到时为空
     */
    private Optional<WarframeOfficialRefreshConflictDTO.TaskDTO> active(String scope) {
        return sharedStateStore.<UUID>get(ACTIVE_REFRESH_PREFIX + scope, UUID.class).flatMap(adminTaskService::find)
            .filter(event -> event.status() == AdminTaskStatus.QUEUED || event.status() == AdminTaskStatus.RUNNING)
            .map(event -> task(event, scope));
    }

    /**
     * 返回任务。
     *
     * @param event 事件
     * @param scope 作用域
     * @return 任务
     */
    private static WarframeOfficialRefreshConflictDTO.TaskDTO task(AdminTaskDTO event, String scope) {
        String prefix = scope.equals(ALL_SCOPE) ? REFRESH_ALL_TASK_PREFIX : REFRESH_TASK_PREFIX;
        String type = event.taskType();
        String ref = type.startsWith(prefix) ? type.substring(prefix.length()) : type;
        if (!scope.equals(ALL_SCOPE) && ref.endsWith(":" + scope))
            ref = ref.substring(0, ref.length() - scope.length() - 1);
        return new WarframeOfficialRefreshConflictDTO.TaskDTO(event.taskId(), scope.equals(ALL_SCOPE) ? null : scope,
            ref, "REFRESH", event.status().name(), event.updatedAt());
    }

    /**
     * 单独丢弃与采纳登记共用准入锁，任务排队后也不能删除候选对象。
     *
     * @param id 待丢弃批次标识。
     */
    @Override
    public void discardPreview(String id) {
        warframeOfficialRefreshCoordination.reserve(() -> {
            BusinessAssert.isTrue(adminTaskService.findActive(APPLY_TASK_PREFIX + id).isEmpty(),
                OfficialApprovalErrorCode.APPLY_IN_PROGRESS);
            warframeOfficialImportService.discard(id);
            return null;
        });
    }

    /**
     * 校验Warframe官方刷新准入的约束，并拒绝不合法的输入或配置。
     *
     * @param productPath 商品路径
     */
    private void validate(String productPath) {
        if (productPath != null)
            BusinessAssert.isTrue(warframeOfficialSnapshotParser.supportedPaths().contains(productPath),
                WarframeManagementErrorCode.INVALID_OFFICIAL_DATA_DOMAIN);
    }
}
