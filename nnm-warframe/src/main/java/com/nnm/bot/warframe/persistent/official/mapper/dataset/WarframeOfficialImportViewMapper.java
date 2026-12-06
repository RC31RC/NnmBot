package com.nnm.bot.warframe.persistent.official.mapper.dataset;

import com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot.WarframeOfficialRawRecordDTO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.snapshot.WarframeOfficialRawRecordVO;
import com.nnm.bot.common.response.PageResult;
import com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot.WarframeOfficialVersionDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot.WarframeOfficialPreviewDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot.WarframeOfficialRecordChangeDTO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.snapshot.WarframeOfficialVersionVO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.snapshot.WarframeOfficialPreviewVO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.snapshot.WarframeOfficialRecordChangeVO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.snapshot.WarframeOfficialFieldChangeVO;

/** 将数据集传输快照转换为管理端展示合同，不在 Controller 暴露内部 DTO。 */
public final class WarframeOfficialImportViewMapper {
    /**
     * 禁止实例化，仅通过本类的静态方法使用此能力。
     */
    private WarframeOfficialImportViewMapper() {}

    /**
     * 将非受管官方版本数据转换为前端版本选项。
     *
     * @param warframeOfficialVersion 待处理的字段值。
     * @return 可供刷新选择的官方版本。
     */
    public static WarframeOfficialVersionVO version(WarframeOfficialVersionDTO warframeOfficialVersion) {
        return warframeOfficialVersion == null ? null
            : new WarframeOfficialVersionVO(warframeOfficialVersion.ref(), warframeOfficialVersion.commit());
    }

    /**
     * 生成变更预览，供后续确认采纳。
     *
     * @param warframeOfficialPreview 待处理的字段值。
     * @return 冻结官方数据批次的变更预览。
     */
    public static WarframeOfficialPreviewVO preview(WarframeOfficialPreviewDTO warframeOfficialPreview) {
        return new WarframeOfficialPreviewVO(warframeOfficialPreview.id(), version(warframeOfficialPreview.version()),
            warframeOfficialPreview.buildId(), warframeOfficialPreview.baselineId(), warframeOfficialPreview.status(),
            warframeOfficialPreview.expiresAt(), warframeOfficialPreview.totalBytes(),
            warframeOfficialPreview.addedRecords(), warframeOfficialPreview.changedRecords(),
            warframeOfficialPreview.removedRecords(), warframeOfficialPreview.unmappedPaths(),
            warframeOfficialPreview.files().stream()
                .map(file -> new WarframeOfficialPreviewVO.FileChangeVO(file.path(), file.sha256(), file.bytes(),
                    file.recordCount(), file.changeType(), file.addedRecords(), file.changedRecords(),
                    file.removedRecords()))
                .toList(),
            warframeOfficialPreview.applyError(), warframeOfficialPreview.retryExpiresAt());
    }

    /**
     * 将按需读取的原始记录转换为管理端展示合同。
     *
     * @param warframeOfficialRawRecord 原始版本记录。
     * @return 当前待审核候选的原文。
     */
    public static WarframeOfficialRawRecordVO record(WarframeOfficialRawRecordDTO warframeOfficialRawRecord) {
        return new WarframeOfficialRawRecordVO(warframeOfficialRawRecord.incomingJson(),
            warframeOfficialRawRecord.incomingLocalizedJson());
    }

    /**
     * 对比当前数据并生成待采纳变更。
     *
     * @param page 从一开始的页码。
     * @return 包含当前页记录及总数的分页结果。
     */
    public static PageResult<WarframeOfficialRecordChangeVO> changes(PageResult<WarframeOfficialRecordChangeDTO> page) {
        return PageResult.of(
            page.records().stream()
                .map(value -> new WarframeOfficialRecordChangeVO(value.path(), value.recordKey(), value.displayName(),
                    value.fieldChanges().stream().map(field -> new WarframeOfficialFieldChangeVO(field.pointer(),
                        field.previousJson(), field.incomingJson())).toList()))
                .toList(),
            page.current(), page.size(), page.total());
    }
}
