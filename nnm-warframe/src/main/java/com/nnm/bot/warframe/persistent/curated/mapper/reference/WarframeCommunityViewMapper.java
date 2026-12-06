package com.nnm.bot.warframe.persistent.curated.mapper.reference;

import com.nnm.bot.common.response.PageResult;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityPreviewPageDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityPendingPreviewDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.reference.WarframeCommunityPendingPreviewVO;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.reference.WarframeCommunityFieldChangeVO;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.reference.WarframeCommunityOperationVO;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.reference.WarframeCommunityPreviewPageVO;
import java.util.LinkedHashMap;
import java.util.Map;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.reference.WarframeCommunityImportIssueVO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityOperationDTO;
import java.util.List;

/** 冻结的社区预览快照只作为 DTO 流转，前端只接收分页 VO。 */
public final class WarframeCommunityViewMapper {
    /**
     * 禁止实例化，仅通过本类的静态方法使用此能力。
     */
    private WarframeCommunityViewMapper() {}

    /**
     * 将待审核索引转换为管理员展示项。
     *
     * @param warframeCommunityPendingPreview 已过滤失效项的预览索引。
     * @return 管理端待审核列表项。
     */
    public static WarframeCommunityPendingPreviewVO
        pending(WarframeCommunityPendingPreviewDTO warframeCommunityPendingPreview) {
        return new WarframeCommunityPendingPreviewVO(warframeCommunityPendingPreview.id(),
            warframeCommunityPendingPreview.dataset(), warframeCommunityPendingPreview.createdAt(),
            warframeCommunityPendingPreview.expiresAt(), warframeCommunityPendingPreview.inputCount(),
            warframeCommunityPendingPreview.addedCount(), warframeCommunityPendingPreview.changedCount(),
            warframeCommunityPendingPreview.invalidCount());
    }

    /**
     * 将当前页的社区导入差异映射为管理端展示对象。
     *
     * @param warframeCommunityPreviewPage 已分页的社区预览数据。
     * @return 供管理端审核使用的预览页。
     */
    public static WarframeCommunityPreviewPageVO preview(WarframeCommunityPreviewPageDTO warframeCommunityPreviewPage) {
        PageResult<WarframeCommunityOperationDTO> operations = warframeCommunityPreviewPage.operations();
        List<WarframeCommunityOperationVO> records = operations.records().stream().map(operation -> {
            Map<String, WarframeCommunityFieldChangeVO> fields = new LinkedHashMap<>();
            operation.fields().forEach(
                (key, field) -> fields.put(key, new WarframeCommunityFieldChangeVO(field.before(), field.after())));
            return new WarframeCommunityOperationVO(operation.id(), operation.key(), operation.type(),
                operation.value(), operation.baselineId(), operation.baselineVersion(), fields);
        }).toList();
        return new WarframeCommunityPreviewPageVO(warframeCommunityPreviewPage.id(),
            warframeCommunityPreviewPage.dataset(), warframeCommunityPreviewPage.createdAt(),
            warframeCommunityPreviewPage.expiresAt(), warframeCommunityPreviewPage.inputCount(),
            warframeCommunityPreviewPage.addedCount(), warframeCommunityPreviewPage.changedCount(),
            warframeCommunityPreviewPage.invalidCount(),
            warframeCommunityPreviewPage.issues().stream()
                .map(issue -> new WarframeCommunityImportIssueVO(issue.recordNumber(), issue.key(), issue.field(),
                    issue.message()))
                .toList(),
            PageResult.of(records, operations.current(), operations.size(), operations.total()));
    }
}
