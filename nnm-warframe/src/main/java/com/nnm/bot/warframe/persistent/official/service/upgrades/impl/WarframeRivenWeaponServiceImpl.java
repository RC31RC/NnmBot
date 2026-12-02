package com.nnm.bot.warframe.persistent.official.service.upgrades.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenWeaponService;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenWeaponDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenFamilyDTO;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialRecordReadService;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.OfficialRivenWeaponDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.equipment.OfficialWeaponDTO;
import static com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues.values;
import static com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues.first;
import static com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues.decimal;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Objects;
import java.util.Comparator;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.Set;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.OfficialRivenWeaponDTO.MarketListingsDTO;

/** 仅在规范化名称唯一对应一个稳定武器身份时解析周紫卡兼容武器。 */
@Service
public class WarframeRivenWeaponServiceImpl implements WarframeRivenWeaponService {

    /** 已采纳武器与市场挂接明细。 */
    @Resource
    private WarframeOfficialRecordReadService catalog;

    /** 官方装备索引用于沿真实父路径查找同族武器。 */
    @Resource
    private WarframeOfficialLookupService officialLookup;

    @Override
    public Optional<WarframeRivenFamilyDTO> family(String weaponKey) {
        Map<String, WarframeOfficialRecordReadDTO> records = catalog.records(WarframeOfficialDataDomain.RIVEN_WEAPON)
            .stream().collect(Collectors.toMap(WarframeOfficialRecordReadDTO::bkey, Function.identity()));
        WarframeOfficialRecordReadDTO selected = records.get(weaponKey);
        if (selected == null)
            return Optional.empty();
        Map<String, WarframeOfficialNameDTO> names =
            officialLookup.nameIndex(WarframeOfficialDataDomain.WEAPON).items();
        String root = familyRoot(weaponKey, records, names);
        List<WarframeOfficialRecordReadDTO> members =
            records.values().stream().filter(record -> root.equals(familyRoot(record.bkey(), records, names)))
                .sorted(Comparator
                    .comparing(WarframeOfficialRecordReadDTO::officialName, Comparator.nullsLast(String::compareTo))
                    .thenComparing(WarframeOfficialRecordReadDTO::bkey))
                .toList();
        List<MarketIdentity> identities = members.stream().map(record -> (OfficialRivenWeaponDTO)record.data())
            .filter(Objects::nonNull).flatMap(data -> values(data.getMarketListings()).stream())
            .map(listing -> new MarketIdentity(first(listing.getSlug(), listing.getUrlName()),
                first(listing.getRivenType())))
            .filter(identity -> CharSequenceUtil.isNotBlank(identity.slug())
                && CharSequenceUtil.isNotBlank(identity.type()))
            .distinct().toList();
        // 同一父路径仍可能挂接到多种市场身份，冲突时保留确定的装备范围和所选武器。
        MarketIdentity identity = identities.size() == 1 ? identities.getFirst() : new MarketIdentity("", "");
        OfficialRivenWeaponDTO data = (OfficialRivenWeaponDTO)selected.data();
        return Optional.of(new WarframeRivenFamilyDTO(weapon(selected),
            members.stream().map(WarframeRivenWeaponServiceImpl::weapon).toList(), identity.slug(), identity.type(),
            data == null ? null : decimal(data.getDisposition())));
    }

    private static String familyRoot(String key, Map<String, WarframeOfficialRecordReadDTO> records,
        Map<String, WarframeOfficialNameDTO> names) {
        Set<String> seen = new LinkedHashSet<>();
        String current = key;
        while (seen.add(current)) {
            WarframeOfficialNameDTO name = names.get(current);
            if (name == null || name.parentName() == null || !records.containsKey(name.parentName()))
                return current;
            current = name.parentName();
        }
        return key;
    }

    private static WarframeRivenWeaponDTO weapon(WarframeOfficialRecordReadDTO record) {
        OfficialRivenWeaponDTO data = (OfficialRivenWeaponDTO)record.data();
        return new WarframeRivenWeaponDTO(record.bkey(), record.localizedName(), record.officialName(),
            data == null ? null : first(data.getIconUrl()));
    }

    /** 市场武器族和数值使用的类别必须同时确认。 */
    private record MarketIdentity(String slug, String type) {
    }

    /**
     * 按规范化武器名称建立紫卡武器索引，保留重名候选。
     *
     * @return 以本方法约定的业务键组织的数据映射。
     */
    public Map<String, WarframeRivenWeaponDTO> index() {
        Map<String, List<WarframeRivenWeaponDTO>> candidates = new HashMap<>();
        for (WarframeOfficialRecordReadDTO record : catalog.records(WarframeOfficialDataDomain.WEAPON)) {
            String icon = record.data() instanceof OfficialWeaponDTO value ? value.getIconUrl() : null;
            WarframeRivenWeaponDTO weapon =
                new WarframeRivenWeaponDTO(record.bkey(), record.localizedName(), record.officialName(), icon);
            add(candidates, record.officialName(), weapon);
            add(candidates, record.localizedName(), weapon);
        }
        // 根目录已按维护类别择优；子表只加载这些根，避免官方别名泄漏到自维护树。
        List<WarframeOfficialRecordReadDTO> rivenRecords = catalog.records(WarframeOfficialDataDomain.RIVEN_WEAPON);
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
            List<WarframeRivenWeaponDTO> ordinary = options.stream().filter(
                weapon -> !weapon.uniqueName().contains("PvPVariant") && !weapon.uniqueName().contains("Doppelganger"))
                .toList();
            Set<String> identities = new LinkedHashSet<>();
            for (WarframeRivenWeaponDTO weapon : ordinary)
                identities.add(weapon.uniqueName());
            if (identities.size() == 1)
                index.put(name, ordinary.stream().filter(weapon -> CharSequenceUtil.isNotBlank(weapon.iconUrl()))
                    .findFirst().orElse(ordinary.getFirst()));
        });
        return Map.copyOf(index);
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
