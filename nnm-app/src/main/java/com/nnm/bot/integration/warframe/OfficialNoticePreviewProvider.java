package com.nnm.bot.integration.warframe;

import com.nnm.bot.admin.service.system.notification.AdminNoticePreviewProvider;
import com.nnm.bot.warframe.persistent.official.service.dataset.WarframeOfficialImportService;
import jakarta.annotation.Resource;
import java.util.Set;
import org.springframework.stereotype.Component;

/** 在应用组装层将管理端待办关联到官方资料审核批次。 */
@Component
public class OfficialNoticePreviewProvider implements AdminNoticePreviewProvider {
    /** 由官方资料服务核实批次状态及有效期。 */
    @Resource
    private WarframeOfficialImportService warframeOfficialImportService;

    /** 只查询候选批次标识，不加载预览正文。 */
    @Override
    public Set<String> pendingPreviewIds(Set<String> previewIds) {
        return warframeOfficialImportService.pendingPreviewIds(previewIds);
    }
}
