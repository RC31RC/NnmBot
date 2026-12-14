package com.nnm.bot.warframe.persistent.official.service.upgrades.impl;

import com.nnm.bot.warframe.persistent.curated.constant.WarframeCommunityMappingScope;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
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
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import static com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues.*;

/** 以市场词条编码为入口，补充同一词条在 DE 各武器类别中的数值参数。 */
@Service
public class WarframeRivenAttributeServiceImpl implements WarframeRivenAttributeService {
    private static final String CLASS_PARAMETER = "signed_per_class_upgrade_parameters";
    private static final Pattern EFFECT_PREFIX =
        Pattern.compile("^[+＋−-]?\\h*(?:\\|(?:stat\\d+|status|val)\\|\\h*[%％]?\\h*)?", Pattern.CASE_INSENSITIVE);
    /** 读取已审核的市场编码和官方分类标签关联。 */
    @Resource
    private WarframeCommunityCatalogService communityCatalog;
    /** 官方属性与类别定义来自独立的已采纳快照。 */
    @Resource
    private WarframeOfficialRecordReadService warframeOfficialRecordReadService;

    /**
     * 读取已采纳的官方紫卡属性定义，供词条解析与数值分析使用。
     *
     * @return 按当前条件筛选或转换后的数据集合。
     */
    @Override
    public List<WarframeRivenAttributeDTO> definitions() {
        List<OfficialRivenAttributeDTO> attributes =
            warframeOfficialRecordReadService.records(WarframeOfficialDataDomain.RIVEN_ATTRIBUTE).stream()
                .map(row -> (OfficialRivenAttributeDTO)row.data()).toList();
        List<OfficialRivenDefinitionDTO> classes =
            warframeOfficialRecordReadService.records(WarframeOfficialDataDomain.RIVEN_DEFINITION).stream()
                .map(row -> (OfficialRivenDefinitionDTO)row.data()).toList();
        Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings = communityCatalog.mappingTargets();
        List<WarframeRivenAttributeDTO> result = new ArrayList<>();
        for (OfficialRivenAttributeDTO officialRivenAttribute : attributes) {
            Set<String> exclusive = new HashSet<>();
            for (String group : values(officialRivenAttribute.getExclusiveTo()))
                exclusive.add(first(group));
            List<ParameterDTO> parameters = new ArrayList<>();
            for (OfficialRivenAttributeDTO.OfficialEntriesDTO officialEntries : values(
                officialRivenAttribute.getOfficialEntries())) {
                for (OfficialRivenAttributeDTO.OfficialEntriesUpgradeValuesDTO parameter : values(
                    officialEntries.getUpgradeValues())) {
                    parameters.add(new ParameterDTO(first(officialEntries.getRivenUniqueName()),
                        first(officialEntries.getTag()), decimal(parameter.getValue()), first(parameter.getLocTag()),
                        first(parameter.getLocTagZh(), parameter.getLocTag()), bool(parameter.getReverseValueSymbol()),
                        first(officialEntries.getParameterSemantics())));
                }
            }
            String code = first(officialRivenAttribute.getSlug(), officialRivenAttribute.getUrlName());
            if (!Boolean.TRUE.equals(officialRivenAttribute.getSearchOnly()))
                WarframeCommunityMappingScope.RIVEN_ATTRIBUTE_TAG.target(mappings, code)
                    .ifPresent(tag -> addClassParameters(parameters, classes, tag));
            result.add(new WarframeRivenAttributeDTO(code,
                effectName(first(officialRivenAttribute.getEffectZh(), officialRivenAttribute.getEffect())),
                effectName(first(officialRivenAttribute.getEffect(), officialRivenAttribute.getNameEn())),
                first(officialRivenAttribute.getGroup()),
                officialRivenAttribute.isPresent("negativeOnly")
                    ? bool(officialRivenAttribute.getNegativeOnly_dc2c5e2a())
                    : bool(officialRivenAttribute.getNegativeOnly()),
                officialRivenAttribute.isPresent("positiveIsNegative")
                    ? bool(officialRivenAttribute.getPositiveIsNegative_50714505())
                    : bool(officialRivenAttribute.getPositiveIsNegative()),
                first(officialRivenAttribute.getPrefix()), bool(officialRivenAttribute.getSearchOnly()),
                first(officialRivenAttribute.getSuffix()), first(officialRivenAttribute.getUnits()),
                Set.copyOf(exclusive), List.copyOf(parameters)));
        }
        return result;
    }

    /** 词条名去掉官方的方向符号和数值占位符，保留描述和类别系数。 */
    private static String effectName(String value) {
        return value == null ? null : EFFECT_PREFIX.matcher(value).replaceFirst("");
    }

    /** 只读取同一标签在各类别已经发布的系数；实际选取由命令分析的武器类别决定。 */
    private static void addClassParameters(List<ParameterDTO> collected, List<OfficialRivenDefinitionDTO> classes,
        String tag) {
        for (OfficialRivenDefinitionDTO category : classes) {
            String path = category.getUniqueName();
            if (path == null || path.isBlank()
                || collected.stream().anyMatch(row -> path.equals(row.rivenUniqueName())))
                continue;
            List<UpgradeEntriesDTO> matches =
                values(category.getUpgradeEntries()).stream().filter(row -> tag.equals(row.getTag())).toList();
            if (matches.size() != 1)
                continue;
            UpgradeEntriesDTO upgradeEntries = matches.getFirst();
            values(upgradeEntries.getUpgradeValues())
                .forEach(parameter -> collected.add(new ParameterDTO(path, tag, decimal(parameter.getValue()),
                    first(parameter.getLocTag()), first(parameter.getLocTagZh(), parameter.getLocTag()),
                    bool(parameter.getReverseValueSymbol()), CLASS_PARAMETER)));
        }
    }
}
