package com.nnm.bot.warframe.persistent.official.service.record.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.constant.WarframeDatasetCacheNames;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialReferenceKeys;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameIndexDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialRecordReadService;
import com.nnm.bot.warframe.runtime.cache.dataset.WarframeDatasetCache;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;

@Service
public class WarframeOfficialLookupServiceImpl implements WarframeOfficialLookupService {
    /** 源力石名称前的图标不属于外部商品名；仅为本地化表补充索引，保留带标记原名。 */
    private static final Pattern SHARD_MARKER = Pattern.compile("^<SHARD_[A-Z]+_SIMPLE>\\s*");

    @Resource
    private WarframeDatasetCache warframeDatasetCache;
    @Resource
    private WarframeOfficialRecordReadService warframeOfficialRecordReadService;

    /**
     * 按数据集缓存轻量名称源；各自更新，互不连带清空。
     *
     * @param domain 独立 JSON 领域。
     * @return 不可变轻量名称列表。
     */
    @Override
    public WarframeOfficialNameIndexDTO nameIndex(WarframeOfficialDataDomain domain) {
        return warframeDatasetCache.snapshot(WarframeDatasetCacheNames.official(domain),
            WarframeDatasetCacheNames.NAMES, () -> buildNameIndex(domain));
    }

    /**
     * 构建一个独立主表的名称索引；同名候选不会相互覆盖。
     *
     * @param domain 独立 JSON 领域。
     * @return 不可变轻量索引。
     */
    private WarframeOfficialNameIndexDTO buildNameIndex(WarframeOfficialDataDomain domain) {
        Map<String, WarframeOfficialNameDTO> items = new LinkedHashMap<>();
        Map<String, List<String>> names = new LinkedHashMap<>();
        for (WarframeOfficialNameDTO warframeOfficialName : warframeOfficialRecordReadService.names(domain)) {
            String key = WarframeOfficialNameIndexDTO.identity(domain.domainCode(), warframeOfficialName.bkey());
            items.put(key, warframeOfficialName);
            String terminal = warframeOfficialName.bkey().substring(warframeOfficialName.bkey().lastIndexOf('/') + 1);
            String english = warframeOfficialName.officialName();
            String shardName = domain == WarframeOfficialDataDomain.ITEM_LOCALIZATION && english != null
                && english.startsWith("<SHARD_") ? SHARD_MARKER.matcher(english).replaceFirst("") : null;
            String localized = warframeOfficialName.localizedName();
            String translatedShard =
                shardName != null && localized != null ? SHARD_MARKER.matcher(localized).replaceFirst("") : null;
            Stream
                .concat(WarframeOfficialReferenceKeys.identities(domain, warframeOfficialName.bkey()).stream(),
                    Stream.of(english, warframeOfficialName.localizedName(), terminal, shardName, translatedShard))
                .filter(Objects::nonNull).flatMap(value -> WarframeNameNormalizer.itemSearchNames(value).stream())
                .map(WarframeNameNormalizer::item).filter(value -> !CharSequenceUtil.isBlank(value)).distinct()
                .forEach(name -> names.computeIfAbsent(name, ignored -> new ArrayList<>()).add(key));
        }
        Map<String, List<String>> frozen = new LinkedHashMap<>();
        names.forEach((key, values) -> frozen.put(key, List.copyOf(values)));
        return new WarframeOfficialNameIndexDTO(Collections.unmodifiableMap(items), Map.copyOf(frozen));
    }

    /**
     * 合并本次同表引用并执行真正的批量补查。
     *
     * @param domain 独立 JSON 领域。
     * @param keys 本次需要的业务键。
     * @return 不包含查无记录占位值的查询结果。
     */
    @Override
    public Map<String, WarframeOfficialRecordReadDTO> records(WarframeOfficialDataDomain domain,
        Collection<String> keys) {
        List<String> normalized = keys.stream().filter(key -> key != null && !CharSequenceUtil.isBlank(key))
            .map(key -> CharSequenceUtil.trim(key).toLowerCase(Locale.ROOT)).distinct().toList();
        return warframeDatasetCache.records(WarframeDatasetCacheNames.official(domain), normalized, missing -> {
            Map<String, WarframeOfficialRecordReadDTO> loaded = new LinkedHashMap<>();
            warframeOfficialRecordReadService.recordsByKeys(domain, List.copyOf(missing))
                .forEach(row -> loaded.put(row.bkey().toLowerCase(Locale.ROOT), row));
            return loaded;
        });
    }

    /**
     * 大关系表先由数据库筛选主键，详情只补查缓存缺失的主记录及所属子树。
     *
     * @param domain 独立 JSON 领域。
     * @param ids 已筛选主键。
     * @return 主键对应的详情投影。
     */
    @Override
    public Map<Long, WarframeOfficialRecordReadDTO> recordsByIds(WarframeOfficialDataDomain domain,
        Collection<Long> ids) {
        return warframeDatasetCache.records(WarframeDatasetCacheNames.official(domain), ids, missing -> {
            Map<Long, WarframeOfficialRecordReadDTO> loaded = new LinkedHashMap<>();
            warframeOfficialRecordReadService.recordsByIds(domain, List.copyOf(missing))
                .forEach(row -> loaded.put(row.databaseId(), row));
            return loaded;
        });
    }
}
