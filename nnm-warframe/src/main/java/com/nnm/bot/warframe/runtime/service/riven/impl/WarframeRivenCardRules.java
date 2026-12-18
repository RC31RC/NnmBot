package com.nnm.bot.warframe.runtime.service.riven.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeRivenSpliceFamily;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityRecordDTO.RivenSpliceDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenAttributeDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenAttributeDTO.ParameterDTO;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.ReferenceRangeStatus;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.SpliceLayout;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenStatType;
import com.nnm.bot.warframe.runtime.parser.riven.WarframeRivenAttributeText;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenCardDTO.AttributeDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenCardDTO.LayoutDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenAnalysisVO.ReferenceRangeVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.SpliceVO;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MAX_RANK;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MIN_POSITIVE_STATS;

/** 把已采纳的分类参数换算为参考范围，并基于已公开配方估算融合结果。 */
final class WarframeRivenCardRules {
    private static final Pattern DAMAGE_ICON = Pattern.compile("<(DT_[A-Z_]+)>");
    static final int MIN_RANK_EVIDENCE = 2;
    private static final double EXPORT_PARAMETER_SCALE = 10;
    private static final double NUMBER_TOLERANCE = 0.051;
    private static final double MULTIPLIER_TOLERANCE = 0.0051;
    private static final String RULE = "PUBLIC_EXPORT_RANGE_V1";
    private static final String SHARED_DAMAGE = "base_damage_/_melee_damage";
    // 参考截图只约束区间，暂以独立规则划档。实际卡面仍保留精确数值。
    private static final List<GradeBand> GRADES = List.of(new GradeBand(.095, "S"), new GradeBand(.075, "A+"),
        new GradeBand(.055, "A"), new GradeBand(.035, "A-"), new GradeBand(.015, "B+"), new GradeBand(-.01, "B"),
        new GradeBand(-.03, "B-"), new GradeBand(-.06, "C+"), new GradeBand(-.08, "C"), new GradeBand(-.10, "C-"));
    private static final double LOW = 0.9;
    private static final double HIGH = 1.1;

    /** 此类型通过静态成员使用，无需创建实例。 */
    private WarframeRivenCardRules() {}

    /** 分析和融合使用相同的武器类别和官方名称回退顺序。 */
    static Map<String, String> attributeDisplayNames(Map<String, WarframeRivenAttributeDTO> definitions,
        WarframeRivenStatType weaponType) {
        Map<String, String> names = new LinkedHashMap<>();
        definitions.forEach((code, definition) -> names.put(code, displayName(code, weaponType,
            CharSequenceUtil.firstNonBlank(definition.effect(), definition.effectEn(), code), definition)));
        return names;
    }

    /** Market 共用编码按已确认的近战类别显示该类武器的卡面名称。 */
    static String displayName(String code, WarframeRivenStatType type, String fallback,
        WarframeRivenAttributeDTO definition) {
        if (definition == null || !type.melee()
            || !(SHARED_DAMAGE.equals(code) || WarframeRivenAttributeText.SHARED_FIRE_RATE.equals(code)))
            return WarframeRivenAttributeText.unsignedEffectName(fallback);
        String classPath = type.modPath();
        return definition.parameters().stream().filter(parameter -> classPath.equals(parameter.rivenUniqueName()))
            .map(WarframeRivenAttributeText::percentCardLabel).filter(CharSequenceUtil::isNotBlank).findFirst()
            .orElseGet(() -> WarframeRivenAttributeText.unsignedEffectName(fallback));
    }

    /**
     * 以至少两条独立词条的交集确定候选等级。单条数值在所有等级均超界时，保留它用于展示， 等级由其余词条确认。支持不同等级的词条冲突时维持待确认。
     *
     * @param rows 带卡面观测数值和单位的词条
     * @param definitions 已采纳的词条基准
     * @param card 已确认的正负词条布局
     * @param type 已确认的武器类别
     * @param disposition 当前武器变体的倾向
     * @return 按等级正序排列的候选，证据不足或互相冲突时为空
     */
    static List<Integer> possibleRanks(List<AttributeDTO> rows, Map<String, WarframeRivenAttributeDTO> definitions,
        LayoutDTO card, WarframeRivenStatType type, Double disposition) {
        if (!card.hasLayout())
            return List.of();
        List<StatScale> evidence = rankEvidence(rows, definitions, card, type, disposition);
        List<StatScale> possible = evidence.stream().filter(StatScale::fitsAnyRank).toList();
        List<StatScale> rankEvidence = evidence.size() - possible.size() == 1 ? possible : evidence;
        return compatibleRanks(rankEvidence);
    }

    /** 补全漏字的武器身份时，每个词条都须支持同一个强化等级。 */
    static boolean corroboratesPhotoWeapon(List<AttributeDTO> rows, Map<String, WarframeRivenAttributeDTO> definitions,
        LayoutDTO card, WarframeRivenStatType type, Double disposition) {
        List<StatScale> evidence = rankEvidence(rows, definitions, card, type, disposition);
        if (evidence.size() != rows.size())
            return false;
        Integer observedRank = card.rank();
        return observedRank == null ? compatibleRanks(evidence).size() == 1
            : evidence.stream().allMatch(stat -> stat.includesObserved(observedRank));
    }

    /** 将可核实的词条转换为兼容强化等级的数值约束。 */
    private static List<StatScale> rankEvidence(List<AttributeDTO> rows,
        Map<String, WarframeRivenAttributeDTO> definitions, LayoutDTO card, WarframeRivenStatType type,
        Double disposition) {
        return rows.stream().map(row -> statScale(row, definitions.get(row.code()), card, type, disposition))
            .filter(Objects::nonNull).toList();
    }

    /** 返回至少两条数值证据共同支持的等级。 */
    private static List<Integer> compatibleRanks(List<StatScale> evidence) {
        if (evidence.size() < MIN_RANK_EVIDENCE)
            return List.of();
        return IntStream.rangeClosed(0, MAX_RANK)
            .filter(rank -> evidence.stream().allMatch(stat -> stat.includesObserved(rank))).boxed().toList();
    }

    /**
     * 将原始观测换算至满级。参考区间确定后，超界值按对应的区间边界评级。
     *
     * @param rows 带原始观测值的卡面词条
     * @param definitions 已采纳的词条基准
     * @param card 已确认的卡型及当前等级
     * @param type 已确认的武器类别
     * @param disposition 当前武器变体的倾向
     * @param weaponKey 武器完整路径，供区间结果追溯
     * @return 与输入同序的满级参考结果
     */
    static List<ReferenceRangeVO> ranges(List<AttributeDTO> rows, Map<String, WarframeRivenAttributeDTO> definitions,
        LayoutDTO card, WarframeRivenStatType type, Double disposition, String weaponKey) {
        return rows.stream().map(row -> {
            WarframeRivenAttributeDTO definition = definitions.get(row.code());
            String unit = unit(definition);
            String display = displayName(row.code(), type, row.displayName(), definition);
            StatScale stat = card.hasLayout() ? statScale(row, definition, card, type, disposition) : null;
            Integer rank = card.rank();
            if (stat == null || rank == null) {
                String reason = stat == null ? "缺少可核对的卡型、类别、单位或系数" : "强化等级待确认";
                return new ReferenceRangeVO(row.code(), display, unit, null, stat == null ? null : stat.lower(MAX_RANK),
                    stat == null ? null : stat.upper(MAX_RANK), null, ReferenceRangeStatus.UNAVAILABLE, reason, RULE,
                    weaponKey, "RIVEN_WEAPON", "PUBLIC_EXPORT", null, null);
            }
            double maxRankValue = stat.valueAtMaxRank(rank);
            double deviation = qualityDeviation(maxRankValue, stat.neutral(), stat.center(MAX_RANK), row.negative());
            boolean inRange = stat.includesObserved(rank);
            return new ReferenceRangeVO(row.code(), display, unit, maxRankValue, stat.lower(MAX_RANK),
                stat.upper(MAX_RANK), deviation * 100,
                inRange ? ReferenceRangeStatus.IN_RANGE : ReferenceRangeStatus.OUT_OF_RANGE, "", RULE, weaponKey,
                "RIVEN_WEAPON", "PUBLIC_EXPORT", position(deviation), grade(Math.clamp(deviation, -0.1, 0.1)));
        }).toList();
    }

    /** 同时用于反推等级和计算满级范围，避免卡型系数、符号或舍入容差在两个阶段不一致。 */
    private static StatScale statScale(AttributeDTO row, WarframeRivenAttributeDTO definition, LayoutDTO card,
        WarframeRivenStatType type, Double disposition) {
        String unit = unit(definition);
        Double rankZeroBase = base(definition, type, disposition, 0);
        if (rankZeroBase == null || row.value() == null || !Double.isFinite(row.value()) || "unknown".equals(unit)
            || !unit.equals(row.observedUnit()))
            return null;
        return new StatScale(row.value(), neutral(unit), rankZeroBase * factor(card, row.negative()),
            "multiplier".equals(unit) ? MULTIPLIER_TOLERANCE : NUMBER_TOLERANCE);
    }

    /** 带原始观测值的单条词条等级刻度，倍率词条以 1 为中性值。 */
    private record StatScale(double observed, double neutral, double rankZeroCenter, double tolerance) {
        private double center(int rank) {
            return rankZeroCenter * (rank + 1);
        }

        private double lower(int rank) {
            double signedCenter = Math.copySign(center(rank), observed - neutral);
            return neutral + Math.min(LOW * signedCenter, HIGH * signedCenter);
        }

        private double upper(int rank) {
            double signedCenter = Math.copySign(center(rank), observed - neutral);
            return neutral + Math.max(LOW * signedCenter, HIGH * signedCenter);
        }

        private boolean includesObserved(int rank) {
            return observed >= lower(rank) - tolerance && observed <= upper(rank) + tolerance;
        }

        /** @return 观测值是否符合任意可升级等级的参考范围。 */
        private boolean fitsAnyRank() {
            return IntStream.rangeClosed(0, MAX_RANK).anyMatch(this::includesObserved);
        }

        private double valueAtMaxRank(int actualRank) {
            return neutral + (observed - neutral) * (MAX_RANK + 1) / (actualRank + 1);
        }
    }

    /** 按卡面已知原料的浮动估算正面成品。两条原料都在卡面时继承较高的原始浮动。 */
    static List<SpliceVO> previews(List<AttributeDTO> rows, Map<String, WarframeRivenAttributeDTO> definitions,
        List<RivenSpliceDTO> recipes, LayoutDTO card, WarframeRivenStatType type, Double disposition) {
        WarframeRivenSpliceFamily family = spliceFamily(type);
        if (family == null)
            return List.of();
        List<SpliceVO> results = new ArrayList<>();
        Set<RivenSpliceDTO> paired = new HashSet<>();
        // 同一配方只展示一次，正面原料排在前面。
        for (AttributeDTO attribute : rows.stream().sorted(Comparator.comparing(AttributeDTO::negative)).toList()) {
            WarframeRivenAttributeDTO source = definitions.get(attribute.code());
            Double sourceRoll = spliceRoll(attribute, source, card, type, disposition);
            for (RivenSpliceDTO recipe : recipes) {
                if (!family.getCode().equals(recipe.weaponFamily())
                    && !WarframeRivenSpliceFamily.ANY.getCode().equals(recipe.weaponFamily()))
                    continue;
                String partner;
                if (attribute.code().equals(recipe.firstAttribute()))
                    partner = recipe.secondAttribute();
                else if (attribute.code().equals(recipe.secondAttribute()))
                    partner = recipe.firstAttribute();
                else
                    continue;
                AttributeDTO partnerRow =
                    rows.stream().filter(other -> partner.equals(other.code())).findFirst().orElse(null);
                String output = recipe.resultAttribute();
                WarframeRivenAttributeDTO target = definitions.get(output);
                if (!hasParameter(target, type) || (partnerRow != null && !paired.add(recipe)))
                    continue;
                Double roll = sourceRoll;
                if (partnerRow != null) {
                    Double partnerRoll = spliceRoll(partnerRow, definitions.get(partner), card, type, disposition);
                    roll = sourceRoll == null || partnerRoll == null ? null : Math.max(sourceRoll, partnerRoll);
                }
                Double targetBase = base(target, type, disposition, card.rank());
                String outputUnit = unit(target);
                Double estimate = null;
                String grade = null;
                if (roll != null && targetBase != null && !"unknown".equals(outputUnit)) {
                    estimate = neutral(outputUnit) + targetBase * factor(card, false) * roll;
                    grade = grade(roll - 1);
                }
                results.add(new SpliceVO(displayName(attribute.code(), type, attribute.displayName(), source),
                    displayName(partner, type, name(definitions, partner), definitions.get(partner)),
                    name(definitions, output), partnerRow != null, estimate, outputUnit, grade));
            }
        }
        return List.copyOf(results);
    }

    /** 负面词条按自身系数还原原始浮动，只有卡面评级才按惩罚越小越好反转偏差。 */
    private static Double spliceRoll(AttributeDTO row, WarframeRivenAttributeDTO definition, LayoutDTO card,
        WarframeRivenStatType type, Double disposition) {
        if (!card.hasLayout() || card.rank() == null)
            return null;
        StatScale stat = statScale(row, definition, card, type, disposition);
        if (stat == null || !stat.includesObserved(card.rank()))
            return null;
        return Math.clamp(Math.abs(stat.observed() - stat.neutral()) / stat.center(card.rank()), LOW, HIGH);
    }

    /**
     * 返回融合配方武器族。
     *
     * @param type 类型
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    static WarframeRivenSpliceFamily spliceFamily(WarframeRivenStatType type) {
        if (type == WarframeRivenStatType.UNKNOWN)
            return null;
        return type.melee() ? WarframeRivenSpliceFamily.MELEE : WarframeRivenSpliceFamily.GUN;
    }

    /**
     * 判断是否存在参数。
     *
     * @param definition 定义
     * @param type 类型
     * @return 是否存在参数
     */
    private static boolean hasParameter(WarframeRivenAttributeDTO definition, WarframeRivenStatType type) {
        return definition != null && definition.parameters().stream()
            .anyMatch(parameter -> type.modPath().equals(parameter.rivenUniqueName()));
    }

    /**
     * 提供计算采用的基准值。
     *
     * @param definition 定义
     * @param type 类型
     * @param disposition 倾向
     * @param rank 排名
     * @return 计算采用的基准值
     */
    private static Double base(WarframeRivenAttributeDTO definition, WarframeRivenStatType type, Double disposition,
        Integer rank) {
        // 官方未标明招架参数与实测角度之间的换算，卡面评级不使用这个参数。
        if (definition != null && "parry_angle".equals(definition.code()))
            return null;
        return parameterBase(definition, type, disposition, rank);
    }

    /** 按类别、等级和倾向换算官方参数；无单位的数值保留标量语义。 */
    private static Double parameterBase(WarframeRivenAttributeDTO definition, WarframeRivenStatType type,
        Double disposition, Integer rank) {
        if (definition == null || type == WarframeRivenStatType.UNKNOWN || disposition == null
            || !Double.isFinite(disposition) || disposition <= 0 || rank == null || rank < 0 || rank > MAX_RANK)
            return null;
        String classPath = type.modPath();
        ParameterDTO first =
            definition.parameters().stream().filter(parameter -> classPath.equals(parameter.rivenUniqueName())
                && "signed_per_class_upgrade_parameters".equals(parameter.semantics())).findFirst().orElse(null);
        if (first == null || first.value() == null || first.value().signum() == 0)
            return null;
        double scale = "percent".equals(unit(definition)) ? 100 : 1;
        return Math.abs(first.value().doubleValue()) * EXPORT_PARAMETER_SCALE * (rank + 1) * disposition * scale;
    }

    /**
     * 返回{@code unit}。
     *
     * @param definition 定义
     * @return {@code unit}文本
     */
    static String unit(WarframeRivenAttributeDTO definition) {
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

    /**
     * 计算或读取中性权重。
     *
     * @param unit {@code unit}
     * @return 中性权重
     */
    private static double neutral(String unit) {
        return "multiplier".equals(unit) ? 1 : 0;
    }

    /**
     * 计算或读取{@code factor}。
     *
     * @param card 卡片
     * @param negative 负面
     * @return {@code factor}
     */
    private static double factor(LayoutDTO card, boolean negative) {
        if (negative)
            return card.positive().size() == 2 ? 0.495 : 0.75;
        return positiveFactor(card.positive().size(), card.negativeCount() > 0);
    }

    /** 紫卡分析和按武器查询的融合参考共用同一卡型系数。 */
    private static double positiveFactor(int positives, boolean hasNegative) {
        if (hasNegative)
            return positives == MIN_POSITIVE_STATS ? 1.2375 : 0.9375;
        return positives == MIN_POSITIVE_STATS ? 0.99 : 0.75;
    }

    /** 按已确认的武器类别读取官方词条说明中的伤害图标标记。 */
    static String damageIcon(WarframeRivenAttributeDTO definition, WarframeRivenStatType type) {
        if (definition == null || type == WarframeRivenStatType.UNKNOWN)
            return null;
        String path = type.modPath();
        for (ParameterDTO parameter : definition.parameters()) {
            if (!path.equals(parameter.rivenUniqueName()) || parameter.description() == null)
                continue;
            Matcher token = DAMAGE_ICON.matcher(parameter.description());
            if (token.find())
                return token.group(1);
        }
        return null;
    }

    /** 按目标卡型计算满级正词条上下限，复用卡面分析的系数。 */
    static String positiveRange(WarframeRivenAttributeDTO definition, WarframeRivenStatType type, Double disposition,
        SpliceLayout layout) {
        Double baseValue = parameterBase(definition, type, disposition, MAX_RANK);
        String unit = unit(definition);
        if (baseValue == null || "unknown".equals(unit) || Boolean.TRUE.equals(definition.negativeOnly()))
            return null;
        double signedValue = Boolean.TRUE.equals(definition.positiveIsNegative()) ? -baseValue : baseValue;
        double center = signedValue * positiveFactor(layout.positives(), layout.hasNegative());
        double low = neutral(unit) + center * LOW;
        double high = neutral(unit) + center * HIGH;
        String format = switch (unit) {
            case "percent" -> "%.1f–%.1f%%";
            case "multiplier" -> "×%.2f–%.2f";
            case "seconds" -> "%.2f–%.2f 秒";
            default -> "参数 %.2f–%.2f";
        };
        return String.format(Locale.ROOT, format, Math.min(low, high), Math.max(low, high));
    }

    /**
     * 相对于参考中值计算品质偏差。正面越强偏差越高，负面扣减越强偏差越低。
     *
     * @param value 按当前单位表示的词条数值
     * @param neutral 无增减时的数值，百分比为 0，倍率为 1
     * @param center 中值到中性值的距离
     * @param negative 是否属于卡面的负面词条
     * @return 可直接用于评级的偏差，正值表示优于中值
     */
    private static double qualityDeviation(double value, double neutral, double center, boolean negative) {
        // 后坐力等词条的实际利弊由卡面方向决定，数值的正负号只参与计算离中性值的距离。
        double relativeEffect = Math.abs(value - neutral) / center;
        return negative ? 1 - relativeEffect : relativeEffect - 1;
    }

    /**
     * 计算或读取位置。
     *
     * @param deviation 偏差
     * @return 位置
     */
    private static double position(double deviation) {
        return Math.clamp((deviation + 0.1) / 0.2, 0, 1);
    }

    /**
     * 返回{@code grade}。
     *
     * @param deviation 偏差
     * @return {@code grade}文本
     */
    private static String grade(double deviation) {
        return GRADES.stream().filter(band -> deviation + 1e-9 >= band.minimum()).map(GradeBand::label).findFirst()
            .orElse("C-");
    }

    private record GradeBand(double minimum, String label) {
    }

    /**
     * 返回名称。
     *
     * @param definitions 定义
     * @param code 协议或业务定义中的编码
     * @return 名称文本
     */
    private static String name(Map<String, WarframeRivenAttributeDTO> definitions, String code) {
        WarframeRivenAttributeDTO definition = definitions.get(code);
        return definition == null ? code : WarframeRivenAttributeText.unsignedEffectName(definition.effect());
    }
}
