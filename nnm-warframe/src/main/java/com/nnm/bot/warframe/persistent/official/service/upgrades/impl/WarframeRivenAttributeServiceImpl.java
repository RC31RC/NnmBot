package com.nnm.bot.warframe.persistent.official.service.upgrades.impl;

import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.OfficialRivenAttributeDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.OfficialRivenDefinitionDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.OfficialRivenDefinitionDTO.UpgradeEntriesDTO;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenAttributeDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenAttributeDTO.ParameterDTO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialRecordReadService;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenAttributeService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import static com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues.*;

/** 读取已采纳词条，并用类别定义补足可唯一核对的系数。 */
@Service
public class WarframeRivenAttributeServiceImpl implements WarframeRivenAttributeService {
    private static final String CLASS_PARAMETER = "signed_per_class_upgrade_parameters";
    /** 官方属性与类别定义来自独立的已采纳快照。 */
    @Resource
    private WarframeOfficialRecordReadService catalog;

    /**
     * 读取已采纳的官方紫卡属性定义，供词条解析与数值分析使用。
     *
     * @return 按当前条件筛选或转换后的数据集合。
     */
    @Override
    public List<WarframeRivenAttributeDTO> definitions() {
        List<OfficialRivenAttributeDTO> attributes = catalog.records(WarframeOfficialDataDomain.RIVEN_ATTRIBUTE)
            .stream().map(row -> (OfficialRivenAttributeDTO)row.data()).toList();
        List<OfficialRivenDefinitionDTO> classes = catalog.records(WarframeOfficialDataDomain.RIVEN_DEFINITION).stream()
            .map(row -> (OfficialRivenDefinitionDTO)row.data()).toList();
        Map<Affixes,
            Long> identities = attributes.stream().filter(row -> !Boolean.TRUE.equals(row.getSearchOnly()))
                .map(row -> Affixes.of(row.getPrefix(), row.getSuffix()))
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        List<WarframeRivenAttributeDTO> result = new ArrayList<>();
        for (OfficialRivenAttributeDTO value : attributes) {
            Set<String> exclusive = new HashSet<>();
            for (String group : values(value.getExclusiveTo()))
                exclusive.add(first(group));
            List<ParameterDTO> parameters = new ArrayList<>();
            for (OfficialRivenAttributeDTO.OfficialEntriesDTO entry : values(value.getOfficialEntries())) {
                for (OfficialRivenAttributeDTO.OfficialEntriesUpgradeValuesDTO parameter : values(
                    entry.getUpgradeValues())) {
                    parameters.add(new ParameterDTO(first(entry.getRivenUniqueName()), first(entry.getTag()),
                        decimal(parameter.getValue()), first(parameter.getLocTag()),
                        first(parameter.getLocTagZh(), parameter.getLocTag()), bool(parameter.getReverseValueSymbol()),
                        first(entry.getParameterSemantics())));
                }
            }
            Affixes key = Affixes.of(value.getPrefix(), value.getSuffix());
            if (!Boolean.TRUE.equals(value.getSearchOnly()) && key.complete() && identities.getOrDefault(key, 0L) == 1)
                supplement(parameters, classes, key);
            result.add(new WarframeRivenAttributeDTO(first(value.getSlug(), value.getUrlName()),
                first(value.getEffectZh(), value.getEffect()), first(value.getEffect(), value.getNameEn()),
                first(value.getGroup()),
                value.isPresent("negativeOnly") ? bool(value.getNegativeOnly_dc2c5e2a())
                    : bool(value.getNegativeOnly()),
                value.isPresent("positiveIsNegative") ? bool(value.getPositiveIsNegative_50714505())
                    : bool(value.getPositiveIsNegative()),
                first(value.getPrefix()), bool(value.getSearchOnly()), first(value.getSuffix()),
                first(value.getUnits()), Set.copyOf(exclusive), List.copyOf(parameters)));
        }
        return result;
    }

    private static void supplement(List<ParameterDTO> collected, List<OfficialRivenDefinitionDTO> classes,
        Affixes key) {
        for (OfficialRivenDefinitionDTO category : classes) {
            String path = category.getUniqueName();
            if (path == null || path.isBlank()
                || collected.stream().anyMatch(row -> path.equals(row.rivenUniqueName())))
                continue;
            // 两张已采纳表中的词缀必须在双方唯一，融合词条共享词缀时交给原有明确条目。
            List<UpgradeEntriesDTO> matched = values(category.getUpgradeEntries()).stream()
                .filter(row -> key.equals(Affixes.of(row.getPrefixTag(), row.getSuffixTag()))).toList();
            if (matched.size() != 1)
                continue;
            UpgradeEntriesDTO entry = matched.getFirst();
            values(entry.getUpgradeValues()).forEach(
                parameter -> collected.add(new ParameterDTO(path, first(entry.getTag()), decimal(parameter.getValue()),
                    first(parameter.getLocTag()), first(parameter.getLocTagZh(), parameter.getLocTag()),
                    bool(parameter.getReverseValueSymbol()), CLASS_PARAMETER)));
        }
    }

    private record Affixes(String prefix, String suffix) {
        static Affixes of(String prefix, String suffix) {
            return new Affixes(first(prefix).toLowerCase(Locale.ROOT), first(suffix).toLowerCase(Locale.ROOT));
        }

        boolean complete() {
            return !prefix.isBlank() && !suffix.isBlank();
        }
    }
}
