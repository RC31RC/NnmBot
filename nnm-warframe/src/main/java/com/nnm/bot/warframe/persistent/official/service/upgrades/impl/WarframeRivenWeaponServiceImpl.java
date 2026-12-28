package com.nnm.bot.warframe.persistent.official.service.upgrades.impl;

import static com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues.decimal;
import static com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues.first;
import static com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues.values;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.constant.WarframeDatasetCacheNames;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.normalization.WarframeNameSimilarity;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.dto.equipment.OfficialWeaponDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameIndexDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.OfficialRivenWeaponDTO.MarketListingsDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.OfficialRivenWeaponDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenFamilyDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenWeaponDTO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialRecordReadService;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenCatalogService;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenWeaponService;
import com.nnm.bot.warframe.runtime.cache.dataset.WarframeDatasetCache;
import jakarta.annotation.Resource;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;

/** 仅在规范化名称唯一对应一个稳定武器身份时解析周紫卡兼容武器。 */
@Service
public class WarframeRivenWeaponServiceImpl implements WarframeRivenWeaponService {
    private static final String FAMILY_DATASET =
        WarframeDatasetCacheNames.official(WarframeOfficialDataDomain.RIVEN_WEAPON);
    private static final String FAMILIES = "riven-families";
    private static final Pattern HAN_NAME = Pattern.compile("\\p{IsHan}{2,32}");
    private static final String PRIME = "VT_PRIME";
    private static final Set<String> RECOMMENDED_VARIANT_TYPES = Set.of(PRIME, "VT_VARIANT", "VT_KUVA", "VT_SYNDICATE");
    private static final Comparator<BigDecimal> BASE_STAT = Comparator.nullsFirst(Comparator.naturalOrder());
    // 同一兼容族用 Prime 作为缺省代表。其余进阶版以官方单次总伤害优先，并以暴击、触发打破并列。
    private static final Comparator<VariantPick> DEFAULT_VARIANT =
        Comparator.comparing((VariantPick row) -> PRIME.equals(row.equipment().getVariantType()))
            .thenComparing(row -> row.equipment().getTotalDamage(), BASE_STAT)
            .thenComparing(row -> row.equipment().getCriticalChance(), BASE_STAT)
            .thenComparing(row -> row.equipment().getProcChance(), BASE_STAT)
            .thenComparing(row -> row.weapon().nameEn(), Comparator.reverseOrder());

    /** 已采纳武器与市场挂接明细。 */
    @Resource
    private WarframeOfficialRecordReadService warframeOfficialRecordReadService;
    /** 与词条兼容性查询共享已采纳的紫卡武器目录。 */
    @Resource
    private WarframeRivenCatalogService warframeRivenCatalogService;

    /** 官方装备索引用于沿真实父路径查找同族武器。 */
    @Resource
    private WarframeOfficialLookupService warframeOfficialLookupService;

    /** 全量武器族由已采纳的紫卡数据版本管理。 */
    @Resource
    private WarframeDatasetCache warframeDatasetCache;

    /**
     * 返回符合当前条件的精确名称集合。
     *
     * @param header 消息头
     * @return 匹配到的Warframe紫卡武器DTO列表
     */
    @Override
    public List<WarframeRivenWeaponDTO> exactNames(String header) {
        WarframeOfficialDataDomain domain = WarframeOfficialDataDomain.RIVEN_WEAPON;
        WarframeOfficialNameIndexDTO index = warframeOfficialLookupService.nameIndex(domain);
        String name = WarframeNameNormalizer.weeklyWeapon(header);
        return index.matches(domain, header).stream().map(index.items()::get).filter(Objects::nonNull)
            .filter(row -> isPlayableWeapon(row.bkey()))
            .filter(row -> header.equalsIgnoreCase(row.bkey())
                || name.equals(WarframeNameNormalizer.weeklyWeapon(row.localizedName()))
                || name.equals(WarframeNameNormalizer.weeklyWeapon(row.officialName())))
            .map(row -> new WarframeRivenWeaponDTO(row.bkey(), row.localizedName(), row.officialName(), null))
            .distinct().toList();
    }

    /**
     * 返回符合当前条件的OCR候选项集合。
     *
     * @param headers 标头
     * @return 匹配到的字符串列表
     */
    @Override
    public List<String> ocrCandidates(List<String> headers) {
        List<String> queries = headers.stream().map(WarframeNameNormalizer::weeklyWeapon)
            .filter(name -> name.length() >= 4 && name.length() <= 32).distinct().toList();
        if (queries.isEmpty())
            return List.of();
        return warframeOfficialLookupService.nameIndex(WarframeOfficialDataDomain.RIVEN_WEAPON).items().values()
            .stream().filter(row -> isPlayableWeapon(row.bkey()))
            .filter(row -> closeToAny(row.localizedName(), queries) || closeToAny(row.officialName(), queries))
            .map(row -> first(row.localizedName(), row.officialName())).filter(Objects::nonNull).distinct().sorted()
            .limit(5).toList();
    }

    /** {@inheritDoc} 只收录等长同音的单字替换或保留两端的中间漏字。 */
    @Override
    public List<WarframeRivenWeaponDTO> titleCorrectionCandidates(String header) {
        String observed = WarframeNameNormalizer.weeklyWeapon(header);
        if (!HAN_NAME.matcher(observed).matches())
            return List.of();
        return warframeOfficialLookupService.nameIndex(WarframeOfficialDataDomain.RIVEN_WEAPON).items().values()
            .stream().filter(row -> isPlayableWeapon(row.bkey()))
            .filter(row -> correctedTitle(observed, WarframeNameNormalizer.weeklyWeapon(row.localizedName())))
            .map(row -> new WarframeRivenWeaponDTO(row.bkey(), row.localizedName(), row.officialName(), null))
            .distinct().sorted(Comparator.comparing(WarframeRivenWeaponDTO::uniqueName)).toList();
    }

    /** 匹配有界的汉字识别误差，要求同音替换只发生在一个位置。 */
    private static boolean correctedTitle(String observed, String name) {
        return missingInnerCharacter(observed, name) || (observed.length() == name.length() && !observed.equals(name)
            && differsByAtMostOne(observed, name) && WarframeNameSimilarity.sameChinesePinyin(observed, name));
    }

    /** 确认已采纳名称和 OCR 证据之间仅有一个中间汉字缺失。 */
    private static boolean missingInnerCharacter(String observed, String name) {
        return name.length() == observed.length() + 1 && HAN_NAME.matcher(name).matches()
            && name.charAt(0) == observed.charAt(0)
            && name.charAt(name.length() - 1) == observed.charAt(observed.length() - 1)
            && differsByAtMostOne(observed, name);
    }

    /**
     * 关闭到{@code Any}。
     *
     * @param name 目标Warframe紫卡武器的名称
     * @param queries 查询集合
     * @return 检查通过时返回 true
     */
    private static boolean closeToAny(String name, List<String> queries) {
        String value = WarframeNameNormalizer.weeklyWeapon(name);
        return value.length() >= 4 && queries.stream().anyMatch(query -> differsByAtMostOne(query, value));
    }

    /**
     * 检查{@code differs}按时间{@code MostOne}是否满足条件。
     *
     * @param first 第一项
     * @param second {@code second}
     * @return 检查通过时返回 true
     */
    private static boolean differsByAtMostOne(String first, String second) {
        if (Math.abs(first.length() - second.length()) > 1)
            return false;
        String shortName = first.length() <= second.length() ? first : second;
        String longName = first.length() <= second.length() ? second : first;
        int mismatch = 0;
        while (mismatch < shortName.length() && shortName.charAt(mismatch) == longName.charAt(mismatch))
            mismatch++;
        if (mismatch == shortName.length())
            return true;
        int shortStart = mismatch + (shortName.length() == longName.length() ? 1 : 0);
        return shortName.regionMatches(shortStart, longName, mismatch + 1, shortName.length() - shortStart);
    }

    /**
     * 返回武器族。
     *
     * @param weaponKey 武器键
     * @return 匹配到的结果，找不到时为空
     */
    @Override
    public Optional<WarframeRivenFamilyDTO> family(String weaponKey) {
        return CharSequenceUtil.isBlank(weaponKey) ? Optional.empty()
            : Optional.ofNullable(familyIndex().byWeapon().get(weaponKey.toLowerCase(Locale.ROOT)));
    }

    /**
     * 列出紫卡武器目录中可查询的武器族。
     *
     * @return 匹配到的Warframe紫卡武器族DTO列表
     */
    @Override
    public List<WarframeRivenFamilyDTO> families() {
        return familyIndex().families();
    }

    /**
     * 返回武器族索引。
     *
     * @return 武器族索引
     */
    private FamilyIndex familyIndex() {
        List<WarframeOfficialRecordReadDTO> weapons = warframeRivenCatalogService.weapons();
        return warframeDatasetCache.project(FAMILY_DATASET, FAMILIES, weapons, () -> {
            Map<String, WarframeOfficialRecordReadDTO> records = weapons.stream()
                .collect(Collectors.toMap(record -> record.bkey().toLowerCase(Locale.ROOT), Function.identity()));
            Map<String, WarframeOfficialNameDTO> names =
                warframeOfficialLookupService.nameIndex(WarframeOfficialDataDomain.WEAPON).items();
            List<WarframeRivenFamilyDTO> families = records.values().stream()
                .collect(Collectors.groupingBy(record -> familyRoot(record.bkey(), records, names))).values().stream()
                .flatMap(group -> projectFamilies(group).stream())
                .sorted(Comparator.comparing(row -> row.selected().uniqueName())).toList();
            return new FamilyIndex(families, families.stream().collect(Collectors
                .toUnmodifiableMap(row -> row.selected().uniqueName().toLowerCase(Locale.ROOT), Function.identity())));
        });
    }

    /** 同一版本的兼容武器族清单及按所选武器查找的索引。 */
    private record FamilyIndex(List<WarframeRivenFamilyDTO> families, Map<String, WarframeRivenFamilyDTO> byWeapon) {
    }

    /**
     * 投影武器族。
     *
     * @param group 组
     * @return 匹配到的Warframe紫卡武器族DTO列表
     */
    private List<WarframeRivenFamilyDTO> projectFamilies(List<WarframeOfficialRecordReadDTO> group) {
        // 部分组合近战的挂牌挂在非可选变体上。仅沿官方父子关系读取族身份，不能把变体列为可选装备。
        List<WarframeOfficialRecordReadDTO> members = group.stream().filter(record -> isPlayableWeapon(record.bkey()))
            .sorted(Comparator
                .comparing(WarframeOfficialRecordReadDTO::officialName, Comparator.nullsLast(String::compareTo))
                .thenComparing(WarframeOfficialRecordReadDTO::bkey))
            .toList();
        if (members.isEmpty())
            return List.of();
        List<MarketIdentity> identities =
            group.stream().flatMap(WarframeRivenWeaponServiceImpl::marketIdentities).distinct().toList();
        // 同一父路径仍可能挂接到多种市场身份，冲突时保留确定的装备范围和所选武器。
        MarketIdentity identity = identities.size() == 1 ? identities.getFirst() : new MarketIdentity("", "", "");
        List<WarframeRivenWeaponDTO> compatible = members.stream().map(WarframeRivenWeaponServiceImpl::weapon).toList();
        return IntStream.range(0, members.size()).mapToObj(index -> {
            OfficialRivenWeaponDTO officialRivenWeapon = (OfficialRivenWeaponDTO)members.get(index).data();
            return new WarframeRivenFamilyDTO(compatible.get(index), compatible, identity.slug(), identity.type(),
                identity.group(), officialRivenWeapon == null ? null : decimal(officialRivenWeapon.getDisposition()));
        }).toList();
    }

    /**
     * 返回推荐变体。
     *
     * @param family 武器族
     * @return 匹配到的结果，找不到时为空
     */
    @Override
    public Optional<WarframeRivenWeaponDTO> recommendationVariant(WarframeRivenFamilyDTO family) {
        Map<String, WarframeOfficialRecordReadDTO> equipment =
            warframeOfficialLookupService.records(WarframeOfficialDataDomain.WEAPON,
                family.compatible().stream().map(WarframeRivenWeaponDTO::uniqueName).toList());
        return recommendationVariant(family, equipment, false);
    }

    /** {@inheritDoc} WFSim 优先使用明确选中的进阶武器，普通版使用默认代表。 */
    @Override
    public String dpsRepresentativeName(WarframeRivenFamilyDTO family) {
        Map<String, WarframeOfficialRecordReadDTO> equipment =
            warframeOfficialLookupService.records(WarframeOfficialDataDomain.WEAPON,
                family.compatible().stream().map(WarframeRivenWeaponDTO::uniqueName).toList());
        return recommendationVariant(family, equipment, true).map(WarframeRivenWeaponDTO::nameEn)
            .orElseGet(() -> family.compatible().stream().map(WarframeRivenWeaponDTO::nameEn)
                .filter(CharSequenceUtil::isNotBlank).min(String::compareTo).orElse(family.selected().nameEn()));
    }

    /**
     * 返回推荐变体集合。
     *
     * @param families 武器族
     * @return 按键组织的Warframe紫卡武器DTO映射
     */
    @Override
    public Map<String, WarframeRivenWeaponDTO> recommendationVariants(List<WarframeRivenFamilyDTO> families) {
        Map<String,
            WarframeOfficialRecordReadDTO> equipment = warframeOfficialLookupService.records(
                WarframeOfficialDataDomain.WEAPON, families.stream().flatMap(family -> family.compatible().stream())
                    .map(WarframeRivenWeaponDTO::uniqueName).distinct().toList());
        Map<String, WarframeRivenWeaponDTO> variants = new HashMap<>();
        // 一个市场族只选一次参考变体，不能由刷新计划遇到的第一个具体变体决定。
        Set<String> resolved = new HashSet<>();
        for (WarframeRivenFamilyDTO family : families) {
            String slug = family.marketSlug();
            if (CharSequenceUtil.isNotBlank(slug) && resolved.add(slug))
                recommendationVariant(family, equipment, false).ifPresent(variant -> variants.put(slug, variant));
        }
        return Map.copyOf(variants);
    }

    /**
     * 返回推荐变体。
     *
     * @param family 武器族
     * @param equipment {@code equipment}
     * @param preferSelected 用户明确选中的进阶版是否拥有优先权
     * @return 匹配到的结果，找不到时为空
     */
    private static Optional<WarframeRivenWeaponDTO> recommendationVariant(WarframeRivenFamilyDTO family,
        Map<String, WarframeOfficialRecordReadDTO> equipment, boolean preferSelected) {
        Comparator<VariantPick> selectionOrder = preferSelected ? Comparator
            .comparing(
                (VariantPick candidate) -> candidate.weapon().uniqueName().equals(family.selected().uniqueName()))
            .thenComparing(DEFAULT_VARIANT) : DEFAULT_VARIANT;
        return family.compatible().stream().filter(weapon -> CharSequenceUtil.isNotBlank(weapon.nameEn()))
            .map(weapon -> variant(weapon, equipment)).flatMap(Optional::stream).max(selectionOrder)
            .map(VariantPick::weapon);
    }

    /**
     * 返回变体。
     *
     * @param weapon 武器
     * @param equipment {@code equipment}
     * @return 匹配到的结果，找不到时为空
     */
    private static Optional<VariantPick> variant(WarframeRivenWeaponDTO weapon,
        Map<String, WarframeOfficialRecordReadDTO> equipment) {
        WarframeOfficialRecordReadDTO record = equipment.get(weapon.uniqueName().toLowerCase(Locale.ROOT));
        if (record != null && record.data() instanceof OfficialWeaponDTO stats && stats.getVariantType() != null
            && RECOMMENDED_VARIANT_TYPES.contains(stats.getVariantType()))
            return Optional.of(new VariantPick(weapon, stats));
        return Optional.empty();
    }

    /** 已确认紫卡成员与其官方装备参数。 */
    private record VariantPick(WarframeRivenWeaponDTO weapon, OfficialWeaponDTO equipment) {
    }

    /** 市场条目必须同时给出族标识和分类，只有别名的记录不参与分族。 */
    private static Stream<MarketIdentity> marketIdentities(WarframeOfficialRecordReadDTO record) {
        if (!(record.data() instanceof OfficialRivenWeaponDTO weapon))
            return Stream.empty();
        return values(weapon.getMarketListings()).stream()
            .map(listing -> new MarketIdentity(first(listing.getSlug(), listing.getUrlName()),
                first(listing.getRivenType()), first(listing.getGroup())))
            .filter(identity -> CharSequenceUtil.isNotBlank(identity.slug())
                && CharSequenceUtil.isNotBlank(identity.type()));
    }

    /** 仅在索引内忽略路径大小写。沿官方父路径寻找最近的独立市场族，避免将独立变体并入基础版。 */
    private static String familyRoot(String key, Map<String, WarframeOfficialRecordReadDTO> records,
        Map<String, WarframeOfficialNameDTO> names) {
        Set<String> seen = new LinkedHashSet<>();
        String current = key.toLowerCase(Locale.ROOT);
        while (seen.add(current)) {
            WarframeOfficialRecordReadDTO record = records.get(current);
            if (isPlayableWeapon(record.bkey()) && marketIdentities(record).findAny().isPresent())
                return current;
            WarframeOfficialNameDTO name = names
                .get(WarframeOfficialNameIndexDTO.identity(WarframeOfficialDataDomain.WEAPON.domainCode(), current));
            if (name == null || CharSequenceUtil.isBlank(name.parentName()))
                return current;
            String parent = name.parentName().toLowerCase(Locale.ROOT);
            if (!records.containsKey(parent))
                return current;
            current = parent;
        }
        return key.toLowerCase(Locale.ROOT);
    }

    /**
     * 返回武器。
     *
     * @param record 记录
     * @return Warframe紫卡武器
     */
    private static WarframeRivenWeaponDTO weapon(WarframeOfficialRecordReadDTO record) {
        OfficialRivenWeaponDTO data = (OfficialRivenWeaponDTO)record.data();
        return new WarframeRivenWeaponDTO(record.bkey(), record.localizedName(), record.officialName(),
            data == null ? null : first(data.getIconUrl()));
    }

    /** 市场武器族和数值使用的类别必须同时确认。 */
    private record MarketIdentity(String slug, String type, String group) {
    }

    /**
     * 按规范化武器名称建立紫卡武器索引，保留重名候选。
     *
     * @return 以本方法约定的业务键组织的数据映射。
     */
    public Map<String, WarframeRivenWeaponDTO> index() {
        Map<String, List<WarframeRivenWeaponDTO>> candidates = new HashMap<>();
        for (WarframeOfficialRecordReadDTO record : warframeOfficialRecordReadService
            .records(WarframeOfficialDataDomain.WEAPON)) {
            String icon = record.data() instanceof OfficialWeaponDTO value ? value.getIconUrl() : null;
            WarframeRivenWeaponDTO weapon =
                new WarframeRivenWeaponDTO(record.bkey(), record.localizedName(), record.officialName(), icon);
            add(candidates, record.officialName(), weapon);
            add(candidates, record.localizedName(), weapon);
        }
        // 根目录已按维护类别择优；子表只加载这些根，避免官方别名泄漏到自维护树。
        List<WarframeOfficialRecordReadDTO> rivenRecords = warframeRivenCatalogService.weapons();
        for (WarframeOfficialRecordReadDTO record : rivenRecords) {
            OfficialRivenWeaponDTO value = (OfficialRivenWeaponDTO)record.data();
            WarframeRivenWeaponDTO weapon = new WarframeRivenWeaponDTO(record.bkey(), record.localizedName(),
                record.officialName(), value == null ? null : value.getIconUrl());
            add(candidates, weapon.nameEn(), weapon);
            add(candidates, weapon.nameZh(), weapon);
            if (value == null)
                continue;
            for (MarketListingsDTO listing : values(value.getMarketListings())) {
                add(candidates, listing.getName(), weapon);
                add(candidates, listing.getNameEn(), weapon);
                add(candidates, listing.getZhName(), weapon);
            }
        }
        Map<String, WarframeRivenWeaponDTO> index = new HashMap<>();
        candidates.forEach((name, options) -> {
            List<WarframeRivenWeaponDTO> ordinary =
                options.stream().filter(weapon -> isPlayableWeapon(weapon.uniqueName())).toList();
            Set<String> identities = new LinkedHashSet<>();
            for (WarframeRivenWeaponDTO weapon : ordinary)
                identities.add(weapon.uniqueName());
            if (identities.size() == 1)
                index.put(name, ordinary.stream().filter(weapon -> CharSequenceUtil.isNotBlank(weapon.iconUrl()))
                    .findFirst().orElse(ordinary.getFirst()));
        });
        return Map.copyOf(index);
    }

    /** 排除导出目录中共用显示名的 PvP 和复制体模板。 */
    private static boolean isPlayableWeapon(String weaponKey) {
        return !weaponKey.contains("PvPVariant") && !weaponKey.contains("Doppelganger");
    }

    /**
     * 将一个武器候选加入指定名称的索引分组。
     *
     * @param index 本次解析或查找使用的业务索引；按已经确认的业务身份组织。
     * @param name 当前业务对象的名称。
     * @param weapon 武器。
     */
    private static void add(Map<String, List<WarframeRivenWeaponDTO>> index, String name,
        WarframeRivenWeaponDTO weapon) {
        String key = WarframeNameNormalizer.weeklyWeapon(name);
        if (CharSequenceUtil.isNotBlank(key) && CharSequenceUtil.isNotBlank(weapon.uniqueName())) {
            index.computeIfAbsent(key, ignored -> new ArrayList<>()).add(weapon);
        }
    }

}
