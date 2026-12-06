package com.nnm.bot.warframe.runtime.service.riven.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** 启动时读入随项目发布的 44bananas 候选，按市场武器族提供只读索引。 */
@Component
class WarframeRivenSaleHints {
    private static final ClassPathResource DATA =
        new ClassPathResource("warframe/riven/44bananas-sale-candidates.json");

    /** 解析随项目验证过的候选文件。 */
    @Resource
    private ObjectMapper jsonObjectMapper;

    private Map<String, Set<String>> hints = Map.of();

    /**
     * 加载Warframe紫卡售卖参考。
     *
     * @throws IOException 发生读取、写入或传输错误
     */
    @PostConstruct
    void load() throws IOException {
        try (InputStream inputStream = DATA.getInputStream()) {
            SaleHintsFile saleHintsFile = jsonObjectMapper.readValue(inputStream, SaleHintsFile.class);
            if (saleHintsFile.weapons() == null || saleHintsFile.weapons().isEmpty())
                throw new IllegalStateException("Empty 44bananas sale-candidate file");
            hints = saleHintsFile.weapons().entrySet().stream()
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, entry -> Set.copyOf(entry.getValue())));
        }
    }

    /**
     * 返回符合当前条件的针对武器集合。
     *
     * @param slug 路由短名
     * @return 匹配到的字符串集合
     */
    Set<String> forWeapon(String slug) {
        return hints.getOrDefault(slug, Set.of());
    }

    /** 项目候选文件包含来源及已经映射到市场编码的正词条。 */
    private record SaleHintsFile(String source, Map<String, List<String>> weapons) {
    }
}
