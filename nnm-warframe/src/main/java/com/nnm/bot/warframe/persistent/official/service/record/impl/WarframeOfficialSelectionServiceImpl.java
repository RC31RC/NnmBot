package com.nnm.bot.warframe.persistent.official.service.record.impl;

import static com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.METADATA_BKEY;
import static com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues.*;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.constant.WarframeCommandCatalog.Category;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemNameDTO;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeItemResolverService;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameIndexDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.world.OfficialRegionDTO.SystemsDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.world.OfficialRegionDTO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialRecordReadService;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialSelectionService;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;
import org.springframework.stereotype.Service;

/** 按命令业务类型选择官方资料，数据访问委托给官方目录服务。 */
@Service
public class WarframeOfficialSelectionServiceImpl implements WarframeOfficialSelectionService {
    /** 装备类资料复用同一份别名表，其他目录保持业务键和片段搜索。 */
    @Resource
    private WarframeItemResolverService warframeItemResolverService;
    /** 关键词查询先过滤名称索引，按命中的主键批量加载详情。 */
    @Resource
    private WarframeOfficialLookupService warframeOfficialLookupService;
    /** 星系子项来自唯一的地区元数据记录。 */
    @Resource
    private WarframeOfficialRecordReadService warframeOfficialRecordReadService;

    /** {@inheritDoc} */
    @Override
    public List<WarframeOfficialRecordReadDTO> find(Category dataset, String keyword) {
        if (dataset == Category.RULE_SYSTEM)
            return systems().stream().filter(row -> matches(row, keyword)).toList();
        List<WarframeOfficialDataDomain> domains = switch (dataset) {
            case REFERENCE_RIVEN_ATTRIBUTE -> List.of(WarframeOfficialDataDomain.RIVEN_ATTRIBUTE);
            case REFERENCE_MARKET_CATALOG -> List.of(WarframeOfficialDataDomain.MARKET_ITEM);
            case REFERENCE_LEGACY_ITEM, REFERENCE_VIRTUAL -> List.of(WarframeOfficialDataDomain.INTERNAL_DEFINITION);
            case RULE_ARCANE_GUIDE -> List.of(WarframeOfficialDataDomain.ARCANE);
            case RULE_ARCHON_SHARD -> List.of(WarframeOfficialDataDomain.UPGRADE);
            case RULE_CHALLENGE -> List.of(WarframeOfficialDataDomain.CHALLENGE);
            case RULE_INTRINSIC, RULE_INTRINSIC_RANK -> List.of(WarframeOfficialDataDomain.INTRINSIC);
            case REFERENCE_ACHIEVEMENT -> List.of(WarframeOfficialDataDomain.ACHIEVEMENT);
            case RULE_TILESET -> List.of(WarframeOfficialDataDomain.TILESET);
            case REFERENCE_CODEX_OBJECT, REFERENCE_CODEX_LORE_FRAGMENT, REFERENCE_CODEX_SONG,
                REFERENCE_CODEX_FIGHTER_FRAME -> List.of(WarframeOfficialDataDomain.CODEX);
            case MOD -> List.of(WarframeOfficialDataDomain.UPGRADE);
            case RESOURCE, FISH -> List.of(WarframeOfficialDataDomain.RESOURCES);
            case COMPANION -> List.of(WarframeOfficialDataDomain.SENTINELS);
            case DRONE -> List.of(WarframeOfficialDataDomain.DRONES);
            case FLAVOUR -> List.of(WarframeOfficialDataDomain.MISC);
            case FUSION_BUNDLE -> List.of(WarframeOfficialDataDomain.FUSION_BUNDLES);
            case BOOSTER_PACK -> List.of(WarframeOfficialDataDomain.REWARD_PACK);
            case CUSTOM -> List.of(WarframeOfficialDataDomain.CUSTOMS);
            case QUEST, KEY -> List.of(WarframeOfficialDataDomain.KEYS);
            case RECIPE -> List.of(WarframeOfficialDataDomain.RECIPE, WarframeOfficialDataDomain.DOJO_RECIPE);
            default -> List.of(WarframeOfficialDataDomain.fromCode(dataset.name()));
        };
        // 部分类型共用主表，先按业务键缩小范围，避免只看鱼类时加载所有资源的详情。
        Predicate<String> categoryKey = switch (dataset) {
            case REFERENCE_CODEX_OBJECT -> key -> key.startsWith("objects/");
            case REFERENCE_CODEX_LORE_FRAGMENT -> key -> key.startsWith("loreFragments/");
            case REFERENCE_CODEX_SONG -> key -> key.startsWith("songs/");
            case REFERENCE_CODEX_FIGHTER_FRAME -> key -> key.startsWith("fighterFrames/");
            case RULE_ARCHON_SHARD -> key -> key.contains("ArchonCrystal") || key.contains("ArchonShard");
            case FISH -> key -> key.contains("/Fish/");
            default -> key -> true;
        };
        return domains.stream().filter(domain -> domain != WarframeOfficialDataDomain.OTHER).flatMap(domain -> {
            List<Long> ids = matchingNames(domain, keyword).stream().filter(name -> categoryKey.test(name.bkey()))
                .map(WarframeOfficialNameDTO::databaseId).toList();
            return warframeOfficialLookupService.recordsByIds(domain, ids).values().stream();
        }).sorted(Comparator.comparing(WarframeOfficialRecordReadDTO::bkey)).toList();
    }

    /**
     * 读取或整理星系与节点资料。
     *
     * @return 当前独立官方记录的摘要及类型化详情组成的列表。
     */
    private List<WarframeOfficialRecordReadDTO> systems() {
        Optional<WarframeOfficialRecordReadDTO> metadata =
            warframeOfficialRecordReadService.record(WarframeOfficialDataDomain.REGION, METADATA_BKEY);
        if (metadata.isEmpty())
            return List.of();
        WarframeOfficialRecordReadDTO root = metadata.get();
        List<WarframeOfficialRecordReadDTO> result = new ArrayList<>();
        for (SystemsDTO system : values(((OfficialRegionDTO)root.data()).getSystems())) {
            String key = first(system.getSystemIndex(), system.getIndex());
            if (CharSequenceUtil.isBlank(key))
                continue;
            result.add(new WarframeOfficialRecordReadDTO(root.databaseId(), root.domain(), "systems/" + key,
                root.productPath(), root.domainCode(), first(system.getNameEn(), system.getName()), system.getZhName(),
                null, null, "", null, null, null, system));
        }
        return result.stream().sorted(Comparator.comparing(WarframeOfficialRecordReadDTO::bkey)).toList();
    }

    /** {@inheritDoc} */
    @Override
    public List<WarframeOfficialNameDTO> matchingNames(WarframeOfficialDataDomain domain, String keyword) {
        String query = CharSequenceUtil.trimToEmpty(keyword).toLowerCase(Locale.ROOT);
        WarframeOfficialNameIndexDTO index = warframeOfficialLookupService.nameIndex(domain);
        // 内部查询允许传完整业务键和空串。只对物品目录中的明确别名收紧到正式名称。
        boolean itemDomain = switch (domain) {
            case WEAPON, WARFRAME, UPGRADE, ARCANE, RESOURCES, SENTINELS, GEAR, COMPONENT -> true;
            default -> false;
        };
        if (itemDomain && !query.isEmpty() && !query.startsWith("/")) {
            WarframeItemNameDTO name = warframeItemResolverService.resolveName(query);
            if (name.alias())
                return name.keys().stream().flatMap(key -> index.publicNames(key).stream()).distinct().toList();
        }
        List<WarframeOfficialNameDTO> matches = index.items().values().stream()
            .filter(row -> matchesName(row.bkey(), row.officialName(), row.localizedName(), query)).toList();
        if (!matches.isEmpty() || !itemDomain || query.isEmpty() || query.startsWith("/"))
            return matches;
        return warframeItemResolverService.suggestQueryNames(keyword, List.of(domain)).keys().stream()
            .flatMap(key -> index.publicNames(key).stream()).distinct().toList();
    }

    /**
     * 判断数据是否符合指定匹配条件。
     *
     * @param warframeOfficialRecordRead 当前数据行。
     * @param keyword 筛选使用的关键词。
     * @return 满足数据是否符合指定匹配条件时为真，否则为假。
     */
    public boolean matches(WarframeOfficialRecordReadDTO warframeOfficialRecordRead, String keyword) {
        return matchesName(warframeOfficialRecordRead.bkey(), warframeOfficialRecordRead.officialName(),
            warframeOfficialRecordRead.localizedName(), CharSequenceUtil.trimToEmpty(keyword).toLowerCase(Locale.ROOT));
    }

    /** 名称索引与完整记录采用相同的业务键及中英文名称匹配规则。 */
    private static boolean matchesName(String key, String officialName, String localizedName, String query) {
        return query.isEmpty()
            || (key + " " + officialName + " " + localizedName).toLowerCase(Locale.ROOT).contains(query);
    }
}
