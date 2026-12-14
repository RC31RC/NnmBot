package com.nnm.bot.warframe.runtime.constant;

import com.nnm.bot.warframe.persistent.curated.constant.WarframeCommunityMappingScope;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenFamilyDTO;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 紫卡参数类别。评级、融合、推荐和排行共用，市场原始记录保持不变。 */
public enum WarframeRivenStatType {
    RIFLE("rifle", "LotusRifleRandomModRare"),
    SHOTGUN("shotgun", "LotusShotgunRandomModRare"),
    PISTOL("pistol", "LotusPistolRandomModRare"),
    ARCHGUN("archgun", "LotusArchgunRandomModRare"),
    MELEE("melee", "PlayerMeleeWeaponRandomModRare"),
    ZAW("zaw", "LotusModularMeleeRandomModRare"),
    KITGUN("kitgun", "LotusModularPistolRandomModRare"),
    UNKNOWN("", "");

    private static final String SECONDARY_GROUP = "secondary";
    private static final Map<String, WarframeRivenStatType> BY_CODE = Arrays.stream(values())
        .collect(Collectors.toUnmodifiableMap(WarframeRivenStatType::code, Function.identity()));

    private final String code;
    private final String modPath;

    /** 关联已采纳的紫卡定义路径，未知类别没有可用参数。 */
    WarframeRivenStatType(String code, String mod) {
        this.code = code;
        this.modPath = mod.isEmpty() ? "" : "/Lotus/Upgrades/Mods/Randomized/" + mod;
    }

    /** @return 供分析结果和推荐使用的类别编码。 */
    public String code() {
        return code;
    }

    /** @return 官方升级参数中的紫卡定义路径。 */
    public String modPath() {
        return modPath;
    }

    /** 组合近战和普通近战共用词条名称与融合方向。 */
    public boolean melee() {
        return this == MELEE || this == ZAW;
    }

    /** 推荐资料的类别键把组合近战归入近战，卡面系数仍区分两类。 */
    public String recommendationCode() {
        return melee() ? MELEE.code : code;
    }

    /** 仅接受已支持的紫卡类别编码。 */
    public static WarframeRivenStatType fromCode(String code) {
        return code == null ? UNKNOWN : BY_CODE.getOrDefault(code, UNKNOWN);
    }

    /**
     * 以审核过的市场族映射为先，存在冲突时停止推断。WM 的空战枪归在步枪，部分副武器
     * 按射击方式归在霰弹枪。守护武器可使用多种紫卡，保留其具体分类。
     */
    public static WarframeRivenStatType resolve(WarframeRivenFamilyDTO family,
        Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings) {
        if (family == null)
            return UNKNOWN;
        WarframeCommunityMappingScope scope = WarframeCommunityMappingScope.RIVEN_STAT_TYPE;
        String slug = family.marketSlug();
        if (slug != null && !slug.isBlank()) {
            List<String> reviewed = scope.targets(mappings).get(scope.normalize(slug));
            if (reviewed != null)
                return reviewed.size() == 1 ? fromCode(reviewed.getFirst()) : UNKNOWN;
        }
        if (ARCHGUN.code.equals(family.marketGroup()))
            return ARCHGUN;
        if (SECONDARY_GROUP.equals(family.marketGroup()))
            return PISTOL;
        return fromCode(family.marketRivenType());
    }
}
