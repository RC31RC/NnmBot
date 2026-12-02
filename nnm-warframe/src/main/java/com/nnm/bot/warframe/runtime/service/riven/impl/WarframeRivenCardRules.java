package com.nnm.bot.warframe.runtime.service.riven.impl;

import com.nnm.bot.warframe.persistent.curated.constant.WarframeRivenSpliceFamily;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityRecordDTO.RivenSpliceDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenAttributeDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenAttributeDTO.ParameterDTO;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.ReferenceRangeStatus;
import com.nnm.bot.warframe.runtime.pojo.query.riven.WarframeRivenInsightsQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenAnalysisVO.AttributeVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenAnalysisVO.ReferenceRangeVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.SpliceVO;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** 把已采纳的分类参数换算为参考范围，并基于已公开配方提供单词条融合估算。 */
final class WarframeRivenCardRules {
    static final int MAX_RANK = 8;
    private static final String RULE = "PUBLIC_EXPORT_RANGE_V1";
    private static final String MOD_PATH = "/Lotus/Upgrades/Mods/Randomized/";
    private static final Map<String,
        String> CLASS_MOD = Map.of("rifle", "LotusRifleRandomModRare", "shotgun", "LotusShotgunRandomModRare", "pistol",
            "LotusPistolRandomModRare", "archgun", "LotusArchgunRandomModRare", "melee",
            "PlayerMeleeWeaponRandomModRare", "zaw", "LotusModularMeleeRandomModRare", "kitgun",
            "LotusModularPistolRandomModRare");
    // 参考截图只约束区间，暂以独立规则划档。实际卡面仍保留精确数值。
    private static final List<GradeBand> GRADES = List.of(new GradeBand(.095, "S"), new GradeBand(.075, "A+"),
        new GradeBand(.055, "A"), new GradeBand(.035, "A-"), new GradeBand(.015, "B+"), new GradeBand(-.01, "B"),
        new GradeBand(-.03, "B-"), new GradeBand(-.06, "C+"), new GradeBand(-.08, "C"), new GradeBand(-.10, "C-"));
    private static final double LOW = 0.9;
    private static final double HIGH = 1.1;

    private WarframeRivenCardRules() {}

    static List<ReferenceRangeVO> ranges(List<AttributeVO> rows, Map<String, WarframeRivenAttributeDTO> definitions,
        WarframeRivenInsightsQuery card, String type, Double disposition, String weaponKey) {
        return rows.stream().map(row -> {
            WarframeRivenAttributeDTO definition = definitions.get(row.code());
            String unit = unit(definition);
            Double base = base(definition, type, disposition, card.rank());
            if (!card.hasLayout() || base == null || row.value() == null || !Double.isFinite(row.value())
                || !unit.equals(row.observedUnit())) {
                return new ReferenceRangeVO(row.code(), row.displayName(), unit, null, null, null,
                    ReferenceRangeStatus.UNAVAILABLE, "缺少可核对的卡型、类别、单位或系数", RULE, weaponKey, "RIVEN_WEAPON",
                    "PUBLIC_EXPORT", null, null);
            }
            double neutral = neutral(unit);
            double center = base * factor(card, row.negative());
            double signedCenter = Math.copySign(center, row.value() - neutral);
            double first = neutral + LOW * signedCenter;
            double second = neutral + HIGH * signedCenter;
            double lower = Math.min(first, second);
            double upper = Math.max(first, second);
            double deviation = deviation(row.value(), neutral, center, row.negative());
            double tolerance = "multiplier".equals(unit) ? 0.0051 : 0.051;
            boolean inRange = row.value() >= lower - tolerance && row.value() <= upper + tolerance;
            return new ReferenceRangeVO(row.code(), row.displayName(), unit, lower, upper, deviation * 100,
                inRange ? ReferenceRangeStatus.IN_RANGE : ReferenceRangeStatus.OUT_OF_RANGE, "", RULE, weaponKey,
                "RIVEN_WEAPON", "PUBLIC_EXPORT", position(deviation), inRange ? grade(deviation) : null);
        }).toList();
    }

    static List<SpliceVO> previews(List<AttributeVO> rows, Map<String, WarframeRivenAttributeDTO> definitions,
        List<RivenSpliceDTO> recipes, WarframeRivenInsightsQuery card, String type, Double disposition) {
        if (type == null || !CLASS_MOD.containsKey(type))
            return List.of();
        WarframeRivenSpliceFamily family =
            List.of("melee", "zaw").contains(type) ? WarframeRivenSpliceFamily.MELEE : WarframeRivenSpliceFamily.GUN;
        List<SpliceVO> results = new ArrayList<>();
        Set<RivenSpliceDTO> paired = new HashSet<>();
        // 双词条都在卡面时优先以正词条估算，同一配方只展示一次。
        for (AttributeVO row : rows.stream().sorted(Comparator.comparing(AttributeVO::negative)).toList()) {
            for (RivenSpliceDTO recipe : recipes) {
                if (!family.getCode().equals(recipe.weaponFamily())
                    && !WarframeRivenSpliceFamily.ANY.getCode().equals(recipe.weaponFamily()))
                    continue;
                String partner;
                if (row.code().equals(recipe.firstAttribute()))
                    partner = recipe.secondAttribute();
                else if (row.code().equals(recipe.secondAttribute()))
                    partner = recipe.firstAttribute();
                else
                    continue;
                boolean onCard = rows.stream()
                    .anyMatch(other -> partner.equals(other.code()) && !(row.negative() && other.negative()));
                String output = recipe.resultAttribute();
                WarframeRivenAttributeDTO target = definitions.get(output);
                WarframeRivenAttributeDTO source = definitions.get(row.code());
                if (!hasParameter(target, type) || (onCard && !paired.add(recipe)))
                    continue;
                Double from = base(source, type, disposition, card.rank());
                Double to = base(target, type, disposition, card.rank());
                String outputUnit = unit(target);
                Double observed = row.value();
                Double estimate = null;
                String grade = null;
                if (card.hasLayout() && !row.negative() && observed != null && Double.isFinite(observed) && from != null
                    && to != null && unit(source).equals(row.observedUnit())) {
                    double delta = deviation(observed, neutral(unit(source)), from * factor(card, false), false);
                    if (Math.abs(delta) <= 0.102) {
                        estimate = neutral(outputUnit) + Math.abs(observed - neutral(unit(source))) * to / from;
                        grade = grade(delta);
                    }
                }
                results.add(new SpliceVO(row.displayName(), name(definitions, partner), name(definitions, output),
                    onCard, estimate, outputUnit, grade));
            }
        }
        return List.copyOf(results);
    }

    private static boolean hasParameter(WarframeRivenAttributeDTO definition, String type) {
        return definition != null && definition.parameters().stream()
            .anyMatch(parameter -> (MOD_PATH + CLASS_MOD.get(type)).equals(parameter.rivenUniqueName()));
    }

    private static Double base(WarframeRivenAttributeDTO definition, String type, Double disposition, Integer rank) {
        if (definition == null || type == null || !CLASS_MOD.containsKey(type) || disposition == null
            || disposition <= 0 || rank == null || rank < 0 || rank > MAX_RANK
            || "parry_angle".equals(definition.code()))
            return null;
        String classPath = MOD_PATH + CLASS_MOD.get(type);
        ParameterDTO first =
            definition.parameters().stream().filter(parameter -> classPath.equals(parameter.rivenUniqueName())
                && "signed_per_class_upgrade_parameters".equals(parameter.semantics())).findFirst().orElse(null);
        if (first == null || first.value() == null || first.value().signum() == 0)
            return null;
        double scale = "percent".equals(unit(definition)) ? 100 : 1;
        return Math.abs(first.value().doubleValue()) * 10 * (rank + 1) * disposition * scale;
    }

    private static String unit(WarframeRivenAttributeDTO definition) {
        if (definition == null)
            return "unknown";
        return switch (Objects.toString(definition.units(), "")) {
            case "percent", "%" -> "percent";
            case "seconds" -> "seconds";
            case "multiply", "multiplier" -> "multiplier";
            case "" -> "scalar";
            default -> "unknown";
        };
    }

    private static double neutral(String unit) {
        return "multiplier".equals(unit) ? 1 : 0;
    }

    private static double factor(WarframeRivenInsightsQuery card, boolean negative) {
        if (negative)
            return card.positive().size() == 2 ? 0.495 : 0.75;
        if (card.negative().isEmpty())
            return card.positive().size() == 2 ? 0.99 : 0.75;
        return card.positive().size() == 2 ? 1.2375 : 0.9375;
    }

    private static double deviation(double value, double neutral, double center, boolean negative) {
        return (Math.abs(value - neutral) / center - 1) * (negative ? -1 : 1);
    }

    private static double position(double deviation) {
        return Math.clamp((deviation + 0.1) / 0.2, 0, 1);
    }

    private static String grade(double deviation) {
        return GRADES.stream().filter(band -> deviation + 1e-9 >= band.minimum()).map(GradeBand::label).findFirst()
            .orElse("C-");
    }

    private record GradeBand(double minimum, String label) {
    }

    private static String name(Map<String, WarframeRivenAttributeDTO> definitions, String code) {
        WarframeRivenAttributeDTO definition = definitions.get(code);
        return definition == null ? code : definition.effect();
    }
}
