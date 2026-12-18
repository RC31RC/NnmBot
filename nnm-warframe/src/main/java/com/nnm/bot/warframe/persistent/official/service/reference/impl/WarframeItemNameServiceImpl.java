package com.nnm.bot.warframe.persistent.official.service.reference.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.constant.WarframeReferenceResolutionStatus;
import com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialReferenceKeys;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.reference.WarframeReferenceResolutionDTO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.persistent.official.service.reference.WarframeItemNameService;
import com.nnm.bot.warframe.persistent.official.service.worldstate.WarframeWorldStateCodebookService;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import jakarta.annotation.Resource;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameIndexDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.worldstate.WarframeWorldStateCodebookEntryDTO;

/** 名称直接查询官方业务表中的有效官方／自维护记录，不依赖社区翻译兜底。 */
@Service
public class WarframeItemNameServiceImpl implements WarframeItemNameService {
    @Resource
    private WarframeOfficialLookupService warframeOfficialLookupService;
    @Resource
    private WarframeWorldStateCodebookService warframeWorldStateCodebookService;

    /**
     * 使用各表轻量名称索引批量匹配；同名多身份保留歧义，语言键按需补查。
     *
     * @param itemKeys 本次请求的完整路径或标准名称。
     * @return 以调用方原始引用组织的解析结果。
     */
    @Override
    public Map<String, WarframeReferenceResolutionDTO> resolveAll(Collection<String> itemKeys) {
        List<String> keys = itemKeys.stream().filter(CharSequenceUtil::isNotBlank).distinct().toList();
        if (keys.isEmpty())
            return Map.of();
        Map<String, Map<String, WarframeOfficialNameDTO>> matches = new LinkedHashMap<>();
        for (WarframeOfficialDataDomain domain : WarframeOfficialDataDomain.values()) {
            if (domain == WarframeOfficialDataDomain.REGION
                || (!domain.itemIndex() && domain != WarframeOfficialDataDomain.ITEM_LOCALIZATION
                    && domain != WarframeOfficialDataDomain.ACTIVITY && domain != WarframeOfficialDataDomain.CHALLENGE))
                continue;
            WarframeOfficialNameIndexDTO index = warframeOfficialLookupService.nameIndex(domain);
            for (String key : keys) {
                for (String identity : index.matches(domain, key)) {
                    WarframeOfficialNameDTO warframeOfficialName = index.items().get(identity);
                    if (warframeOfficialName == null)
                        continue;
                    Map<String, WarframeOfficialNameDTO> found =
                        matches.computeIfAbsent(key, ignored -> new LinkedHashMap<>());
                    String businessKey = WarframeOfficialReferenceKeys.candidates(warframeOfficialName.bkey()).getLast()
                        .toLowerCase(Locale.ROOT);
                    // 同身份的官方记录可能同时来自物品表和本地化表；优先中文，其次保留可展示名称。
                    found.merge(businessKey, warframeOfficialName, (previous, current) -> {
                        if (WarframeNameNormalizer.hasChinese(current.localizedName())
                            && !WarframeNameNormalizer.hasChinese(previous.localizedName()))
                            return current;
                        return displayName(previous) != null ? previous : current;
                    });
                }
            }
        }
        Map<String,
            WarframeWorldStateCodebookEntryDTO> languages = warframeWorldStateCodebookService
                .findLanguages(keys.stream().filter(key -> !matches.containsKey(key) || matches.get(key).values()
                    .stream().noneMatch(item -> WarframeNameNormalizer.hasChinese(item.localizedName()))).toList());
        Map<String, WarframeReferenceResolutionDTO> result = new LinkedHashMap<>();
        for (String key : keys) {
            Map<String, WarframeOfficialNameDTO> found = matches.getOrDefault(key, Map.of());
            if (key.startsWith("/")) {
                String canonical = WarframeOfficialReferenceKeys.candidates(key).getLast().toLowerCase(Locale.ROOT);
                WarframeOfficialNameDTO exact = found.get(canonical);
                if (exact != null)
                    found = Map.of(canonical, exact);
            }
            if (found.size() > 1) {
                result.put(key, new WarframeReferenceResolutionDTO(key, key, key, null,
                    WarframeReferenceResolutionStatus.AMBIGUOUS, List.copyOf(found.keySet())));
            } else if (found.size() == 1) {
                WarframeOfficialNameDTO item = found.values().iterator().next();
                WarframeWorldStateCodebookEntryDTO language = languages.get(key);
                String name = WarframeNameNormalizer.hasChinese(item.localizedName()) ? item.localizedName()
                    : language != null && WarframeNameNormalizer.hasChinese(language.displayName())
                        ? language.displayName() : displayName(item);
                boolean resolved = name != null;
                result.put(key, new WarframeReferenceResolutionDTO(
                    key, resolved ? name : key, item.bkey(), resolved ? item.domainCode() : null, resolved
                        ? WarframeReferenceResolutionStatus.RESOLVED : WarframeReferenceResolutionStatus.UNRESOLVED,
                    resolved ? List.of(item.bkey()) : List.of()));
            } else {
                WarframeWorldStateCodebookEntryDTO language = languages.get(key);
                boolean resolved =
                    language != null && WarframeNameNormalizer.isReadableDisplayName(language.displayName());
                result.put(key,
                    new WarframeReferenceResolutionDTO(
                        key, resolved ? language.displayName() : key, key, resolved ? language.source() : null, resolved
                            ? WarframeReferenceResolutionStatus.RESOLVED : WarframeReferenceResolutionStatus.UNRESOLVED,
                        List.of()));
            }
        }
        return Map.copyOf(result);
    }

    /**
     * 取已命中唯一官方业务身份的可读名称；没有中文译名也不影响解析结果。
     *
     * @param warframeOfficialNameDTO 官方记录的名称投影。
     * @return 真实可展示名称，或 null。
     */
    private static String displayName(WarframeOfficialNameDTO warframeOfficialNameDTO) {
        if (WarframeNameNormalizer.isReadableDisplayName(warframeOfficialNameDTO.localizedName()))
            return warframeOfficialNameDTO.localizedName();
        return WarframeNameNormalizer.isReadableDisplayName(warframeOfficialNameDTO.officialName())
            ? warframeOfficialNameDTO.officialName() : null;
    }
}
