package com.nnm.bot.warframe.runtime.service.riven.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.runtime.cache.WarframeRivenSharedCache;
import com.nnm.bot.warframe.runtime.client.riven.WarframeRivenLensClient;
import com.nnm.bot.warframe.runtime.config.riven.WarframeRivenLensProperties;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenLensSnapshotDTO;
import com.nnm.bot.warframe.runtime.pojo.query.riven.WarframeRivenInsightsQuery;
import com.nnm.bot.warframe.runtime.rawdata.riven.RivenLensGuidanceRawData.GuidanceRawData;
import com.nnm.bot.warframe.runtime.rawdata.riven.RivenLensGuidanceRawData.ProfileRawData;
import com.nnm.bot.warframe.runtime.rawdata.riven.RivenLensGuidanceRawData.StatRawData;
import com.nnm.bot.warframe.runtime.rawdata.riven.RivenLensGuidanceRawData.PositiveRawData;
import com.nnm.bot.warframe.runtime.rawdata.riven.RivenLensGuidanceRawData.SplicingRawData;
import jakarta.annotation.Resource;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

/** 核验 RivenLens 变体分档，为市场榜提供后台计算证据。 */
@Component
class WarframeRivenLensGuidance {
    private static final String SHARED_PREFIX = "lens-profile-v1:";
    private static final WarframeRivenLensSnapshotDTO UNAVAILABLE = new WarframeRivenLensSnapshotDTO(null);
    private static final Set<String> SUPPORTED_CLASSES = Set.of("rifle", "shotgun", "pistol", "melee", "archgun");
    /** RivenLens 与官方使用不同编码的字段，在协议边界对应同一属性。 */
    private static final Map<String,
        String> STAT_CODES = Map.ofEntries(Map.entry("damage", "base_damage_/_melee_damage"),
            Map.entry("fire_rate", "fire_rate_/_attack_speed"), Map.entry("attack_speed", "fire_rate_/_attack_speed"),
            Map.entry("toxin", "toxin_damage"), Map.entry("heat", "heat_damage"), Map.entry("cold", "cold_damage"),
            Map.entry("electricity", "electric_damage"), Map.entry("impact", "impact_damage"),
            Map.entry("slash", "slash_damage"), Map.entry("puncture", "puncture_damage"),
            Map.entry("weapon_recoil", "recoil"), Map.entry("damage_corpus", "damage_vs_corpus"),
            Map.entry("damage_grineer", "damage_vs_grineer"), Map.entry("damage_infested", "damage_vs_infested"),
            Map.entry("initial_combo", "channeling_damage"),
            Map.entry("heavy_attack_efficiency", "channeling_efficiency"),
            Map.entry("combo_count_chance", "chance_to_gain_combo_count"));

    /** 按需读取武器资料。 */
    @Resource
    private WarframeRivenLensClient warframeRivenLensClient;
    /** 将已核验的变体分档提供给其它实例复用。 */
    @Resource
    private WarframeRivenSharedCache warframeRivenSharedCache;
    /** 控制可选资料的读取。 */
    @Resource
    private WarframeRivenLensProperties warframeRivenLensProperties;

    /**
     * 返回挂牌证据。
     *
     * @param day 统计、缓存或查询使用的业务日期
     * @param warframeRivenInsightsQuery 查询
     * @return 证据
     */
    Evidence marketEvidence(LocalDate day, WarframeRivenInsightsQuery warframeRivenInsightsQuery) {
        String weapon = recommendationName(warframeRivenInsightsQuery);
        if (!warframeRivenLensProperties.isEnabled() || CharSequenceUtil.isBlank(weapon))
            return Evidence.EMPTY;
        return warframeRivenSharedCache
            .get(day, snapshotKey(key(warframeRivenInsightsQuery, weapon)), WarframeRivenLensSnapshotDTO.class)
            .map(WarframeRivenLensSnapshotDTO::profile).map(WarframeRivenLensGuidance::tierEvidence)
            .orElse(Evidence.EMPTY);
    }

    /**
     * 返回快照键。
     *
     * @param warframeRivenInsightsQuery 查询
     * @return 对应的快照键
     */
    String snapshotKey(WarframeRivenInsightsQuery warframeRivenInsightsQuery) {
        return snapshotKey(key(warframeRivenInsightsQuery, recommendationName(warframeRivenInsightsQuery)));
    }

    /**
     * 返回获取。
     *
     * @param warframeRivenInsightsQuery 查询
     * @return 匹配到的结果，找不到时为空
     */
    Optional<WarframeRivenLensSnapshotDTO> fetch(WarframeRivenInsightsQuery warframeRivenInsightsQuery) {
        String weapon = recommendationName(warframeRivenInsightsQuery);
        ProfileKey identity = key(warframeRivenInsightsQuery, weapon);
        String filter = SUPPORTED_CLASSES.contains(identity.weaponClass()) ? identity.weaponClass() : null;
        return warframeRivenLensClient.read(weapon, filter).map(
            response -> response.profile() != null && matches(response.profile(), identity) ? response : UNAVAILABLE);
    }

    /**
     * 返回快照键。
     *
     * @param key 用于检索或存储的键
     * @return 对应的快照键
     */
    private String snapshotKey(ProfileKey key) {
        return SHARED_PREFIX + warframeRivenLensProperties.getBaseUrl() + ":" + key.identity() + ":" + key.weaponClass()
            + ":" + key.variantRequired();
    }

    /**
     * 返回推荐名称。
     *
     * @param warframeRivenInsightsQuery 查询
     * @return 推荐名称文本
     */
    private static String recommendationName(WarframeRivenInsightsQuery warframeRivenInsightsQuery) {
        return CharSequenceUtil.blankToDefault(warframeRivenInsightsQuery.recommendationVariantNameEn(),
            warframeRivenInsightsQuery.weaponEnglishName());
    }

    /**
     * 提供对象在相应命名空间下的键。
     *
     * @param warframeRivenInsightsQuery 查询
     * @param weapon 武器
     * @return 对象在相应命名空间下的键
     */
    private static ProfileKey key(WarframeRivenInsightsQuery warframeRivenInsightsQuery, String weapon) {
        String weaponClass = warframeRivenInsightsQuery.statType().recommendationCode();
        return new ProfileKey(WarframeNameNormalizer.phrase(weapon), weaponClass,
            CharSequenceUtil.isNotBlank(warframeRivenInsightsQuery.recommendationVariantNameEn()));
    }

    /**
     * 返回分档依据。
     *
     * @param profileRawData 个人资料原始数据
     * @return 证据
     */
    private static Evidence tierEvidence(ProfileRawData profileRawData) {
        GuidanceRawData guidance = profileRawData.guidance();
        PositiveRawData ordinary = guidance.positives();
        SplicingRawData fused = guidance.splicing();
        Map<String, Integer> tiers = new LinkedHashMap<>();
        Map<String, Integer> fusionTiers = new LinkedHashMap<>();
        Map<String, Integer> negativeTiers = new LinkedHashMap<>();
        if (ordinary != null) {
            addTier(tiers, ordinary.preferred(), 3);
            addTier(tiers, ordinary.useful(), 2);
            addTier(tiers, ordinary.situational(), 1);
        }
        if (fused != null) {
            addTier(fusionTiers, fused.top(), 3);
            addTier(fusionTiers, fused.strong(), 2);
            addTier(fusionTiers, fused.situational(), 1);
            fusionTiers.forEach((code, level) -> tiers.merge(code, level, Math::max));
        }
        if (guidance.negatives() != null) {
            addTier(negativeTiers, guidance.negatives().ideal(), 2);
            addTier(negativeTiers, guidance.negatives().acceptable(), 1);
        }
        return new Evidence(Map.copyOf(tiers), Map.copyOf(fusionTiers), Map.copyOf(negativeTiers),
            profileRawData.variantSpecific() ? profileRawData.variant() : profileRawData.family());
    }

    /**
     * 把 RivenLens 的一个档位折算成市场推荐可用的证据。
     *
     * @param tiers {@code tiers}
     * @param group 组
     * @param level 层级
     */
    private static void addTier(Map<String, Integer> tiers, List<StatRawData> group, int level) {
        CollUtil.emptyIfNull(group).stream().filter(WarframeRivenLensGuidance::valid)
            .forEach(stat -> tiers.merge(canonical(stat), level, Math::max));
    }

    /**
     * 判断是否匹配Warframe RivenLens 推荐。
     *
     * @param profile 个人资料
     * @param key 用于检索或存储的键
     * @return 是否匹配Warframe RivenLens 推荐
     */
    private static boolean matches(ProfileRawData profile, ProfileKey key) {
        if (SUPPORTED_CLASSES.contains(key.weaponClass()) && !key.weaponClass().equals(profile.resolvedClass()))
            return false;
        boolean sameVariant = key.identity().equals(WarframeNameNormalizer.phrase(profile.variant()));
        if (key.variantRequired() || profile.variantSpecific())
            return profile.variantSpecific() && sameVariant;
        return sameVariant || key.identity().equals(WarframeNameNormalizer.phrase(profile.weapon()));
    }

    /**
     * 判断Warframe RivenLens 推荐是否满足约束。
     *
     * @param stat 属性
     * @return Warframe RivenLens 推荐是否满足约束
     */
    private static boolean valid(StatRawData stat) {
        return stat != null && CharSequenceUtil.isNotBlank(stat.stat());
    }

    /**
     * 返回规范。
     *
     * @param stat 属性
     * @return 规范文本
     */
    private static String canonical(StatRawData stat) {
        return STAT_CODES.getOrDefault(stat.stat(), stat.stat());
    }

    /** 正面顺序、融合资格和可接受负面的三种独立参考。 */
    record Evidence(Map<String, Integer> tiers, Map<String, Integer> fusionTiers, Map<String, Integer> negativeTiers,
        String weapon) {
        static final Evidence EMPTY = new Evidence(Map.of(), Map.of(), Map.of(), null);
    }

    /** 缓存键区分变体专属结果和仅有普通武器资料的查询。 */
    private record ProfileKey(String identity, String weaponClass, boolean variantRequired) {
    }
}
