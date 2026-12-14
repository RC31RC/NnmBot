package com.nnm.bot.warframe.runtime.mapper.market;

import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.persistent.official.service.image.WarframeImageResolver;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** 为市场命令解析已入库的货币、信誉和文本图标。 */
@Slf4j
@Component
public class WarframeCurrencyIconMapper {
    /** 提供已采纳的货币与资源引用映射。 */
    @Resource
    private WarframeCommunityCatalogService warframeCommunityCatalogService;
    /** 依据官方图片索引和来源配置解析资源地址。 */
    @Resource
    private WarframeImageResolver warframeImageResolver;

    /**
     * @param role 受管的图标角色
     * @return 图标地址，资料缺失或读取失败时为空，模板继续展示单位文字
     */
    public String resolve(String role) {
        try {
            return warframeCommunityCatalogService.imageUrl(role);
        } catch (RuntimeException failure) {
            log.warn("读取命令图标失败，角色={}", role, failure);
            return null;
        }
    }

    /** 解析市场命令使用的受管文本图标，缺失时由模板保留标签。 */
    public String textIcon(String token) {
        try {
            return warframeImageResolver.resolveTextIcon(token, null);
        } catch (RuntimeException failure) {
            log.warn("读取市场文本图标失败，标识={}", token, failure);
            return null;
        }
    }
}
