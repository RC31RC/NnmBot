package com.nnm.bot.warframe.runtime.service.riven.impl;

import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.util.BooleanUtil;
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
import java.util.regex.Pattern;
import java.util.stream.IntStream;

/** 把已采纳的分类参数换算为参考范围，并基于已公开配方提供单词条融合估算。 */
final class WarframeRivenCardRules {
    private static final Set<String> SEARCH_PLACEHOLDERS = Set.of("has", "none");
    private static final Pattern LEADING_EFFECT_SIGN = Pattern.compile("^[+＋−-]\\s*");

    /** 是否可以出现在实际卡面或推荐结果中。 */
    static boolean cardAttribute(WarframeRivenAttributeDTO details) {
        return CharSequenceUtil.isNotBlank(details.code()) && !BooleanUtil.isTrue(details.searchOnly())
            && !SEARCH_PLACEHOLDERS.contains(details.code());
    }

    static final int MAX_RANK = 8;
    static final int MIN_RANK_EVIDENCE = 2;
    private static final double EXPORT_PARAMETER_SCALE = 10;
    private static final double NUMBER_TOLERANCE = 0.051;
    private static final double MULTIPLIER_TOLERANCE = 0.0051;
    private static final String RULE = "PUBLIC_EXPORT_RANGE_V1";
    private static final String SHARED_DAMAGE = "base_damage_/_melee_damage";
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

    /** 此类型通过静态成员使用，无需创建实例。 */
    private WarframeRivenCardRules() {}

    /** Market 共用词条标识按已确认的武器类别显示对应的实际伤害类型。 */
    static String displayName(String code, String type, String fallback) {
        return SHARED_DAMAGE.equals(code) && ("melee".equals(type) || "zaw".equals(type))
            ? "近战伤害" : unsignedEffectName(fallback);
    }

    /** 去掉官方译名附带的展示符号，词条的实际方向由卡面数值和属性语义确定。 */
    static String unsignedEffectName(String effectName) {
        return LEADING_EFFECT_SIGN.matcher(CharSequenceUtil.trimToEmpty(effectName)).replaceFirst("");
    }

    /**
     * 枚举所有与至少两条可计算词条同时相容的等级。保留区间重叠造成的歧义。
     *
     * @param rows 带卡面观测数值和单位的词条
     * @param definitions 已采纳的词条基准
     * @param card 已确认的正负词条布局
     * @param type 已确认的武器类别
     * @param disposition 当前武器变体的倾向
     * @return 按等级正序排列的候选，证据不足或互相冲突时为空
     */
    static List<Integer> possibleRanks(List<AttributeVO> rows, Map<String, WarframeRivenAttributeDTO> definitions,
        WarframeRivenInsightsQuery card, String type, Double disposition) {
        if (!card.hasLayout())
            return List.of();
        List<StatScale> evidence = rows.stream()
            .map(row -> statScale(row, definitions.get(row.code()), card, type, disposition))
            .filter(Objects::nonNull).toList();
        if (evidence.size() < MIN_RANK_EVIDENCE)
            return List.of();
        return IntStream.rangeClosed(0, MAX_RANK)
            .filter(rank -> evidence.stream().allMatch(stat -> stat.includesObserved(rank))).boxed().toList();
    }

    /**
     * 以游戏的等级倍率将原始观测换算至满级，再比较满级区间及相对中值的偏差。
     *
     * @param rows 带原始观测值的卡面词条
     * @param definitions 已采纳的词条基准
     * @param card 已确认的卡型及当前等级
     * @param type 已确认的武器类别
     * @param disposition 当前武器变体的倾向
     * @param weaponKey 武器完整路径，供区间结果追溯
     * @return 与输入同序的满级参考结果
     */
    static List<ReferenceRangeVO> ranges(List<AttributeVO> rows, Map<String, WarframeRivenAttributeDTO> definitions,
        WarframeRivenInsightsQuery card, String type, Double disposition, String weaponKey) {
        return rows.stream().map(row -> {
            WarframeRivenAttributeDTO definition = definitions.get(row.code());
            String unit = unit(definition);
            String display = displayName(row.code(), type, row.displayName());
            StatScale stat = card.hasLayout() ? statScale(row, definition, card, type, disposition) : null;
            Integer rank = card.rank();
            if (stat == null || rank == null) {
                String reason = stat == null ? "缺少可核对的卡型、类别、单位或系数" : "强化等级待确认";
                return new ReferenceRangeVO(row.code(), display, unit, null, null, null, null,
                    ReferenceRangeStatus.UNAVAILABLE, reason, RULE, weaponKey, "RIVEN_WEAPON",
                    "PUBLIC_EXPORT", null, null);
            }
            double maxRankValue = stat.valueAtMaxRank(rank);
            double deviation = deviation(maxRankValue, stat.neutral(), stat.center(MAX_RANK), row.negative());
            boolean inRange = stat.includesObserved(rank);
            return new ReferenceRangeVO(row.code(), display, unit, maxRankValue, stat.lower(MAX_RANK),
                stat.upper(MAX_RANK), deviation * 100, inRange ? ReferenceRangeStatus.IN_RANGE
                    : ReferenceRangeStatus.OUT_OF_RANGE, "", RULE, weaponKey, "RIVEN_WEAPON", "PUBLIC_EXPORT",
                position(deviation), inRange ? grade(deviation) : null);
        }).toList();
    }

    /** 同时用于反推等级和计算满级范围，避免卡型系数、符号或舍入容差在两个阶段不一致。 */
    private static StatScale statScale(AttributeVO row, WarframeRivenAttributeDTO definition,
        WarframeRivenInsightsQuery card, String type, Double disposition) {
        String unit = unit(definition);
        Double rankZeroBase = base(definition, type, disposition, 0);
        if (rankZeroBase == null || row.value() == null || !Double.isFinite(row.value())
            || "unknown".equals(unit) || !unit.equals(row.observedUnit()))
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

        private double valueAtMaxRank(int actualRank) {
            return neutral + (observed - neutral) * (MAX_RANK + 1) / (actualRank + 1);
        }
    }

    /**
     * 返回符合当前条件的{@code previews}集合。
     *
     * @param rows 数据行集合
     * @param definitions 定义
     * @param recipes {@code recipes}
     * @param card 卡片
     * @param type 类型
     * @param disposition 倾向
     * @return 匹配到的融合配方VO列表
     */
    static List<SpliceVO> previews(List<AttributeVO> rows, Map<String, WarframeRivenAttributeDTO> definitions,
        List<RivenSpliceDTO> recipes, WarframeRivenInsightsQuery card, String type, Double disposition) {
        WarframeRivenSpliceFamily family = spliceFamily(type);
        if (family == null)
            return List.of();
        List<SpliceVO> results = new ArrayList<>();
        Set<RivenSpliceDTO> paired = new HashSet<>();
        // 双词条都在卡面时优先以正词条估算，同一配方只展示一次。
        for (AttributeVO attribute : rows.stream().sorted(Comparator.comparing(AttributeVO::negative)).toList()) {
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
                boolean onCard = rows.stream()
                    .anyMatch(other -> partner.equals(other.code()) && !(attribute.negative() && other.negative()));
                String output = recipe.resultAttribute();
                WarframeRivenAttributeDTO warframeRivenAttribute = definitions.get(output);
                WarframeRivenAttributeDTO source = definitions.get(attribute.code());
                if (!hasParameter(warframeRivenAttribute, type) || (onCard && !paired.add(recipe)))
                    continue;
                Double from = base(source, type, disposition, card.rank());
                Double to = base(warframeRivenAttribute, type, disposition, card.rank());
                String outputUnit = unit(warframeRivenAttribute);
                Double observed = attribute.value();
                Double estimate = null;
                String grade = null;
                if (card.hasLayout() && !attribute.negative() && observed != null && Double.isFinite(observed)
                    && from != null && to != null && unit(source).equals(attribute.observedUnit())) {
                    double delta = deviation(observed, neutral(unit(source)), from * factor(card, false), false);
                    if (Math.abs(delta) <= 0.102) {
                        estimate = neutral(outputUnit) + Math.abs(observed - neutral(unit(source))) * to / from;
                        grade = grade(delta);
                    }
                }
                results.add(new SpliceVO(displayName(attribute.code(), type, attribute.displayName()),
                    displayName(partner, type, name(definitions, partner)), name(definitions, output), onCard, estimate,
                    outputUnit, grade));
            }
        }
        return List.copyOf(results);
    }

    /**
     * 返回融合配方武器族。
     *
     * @param type 类型
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    static WarframeRivenSpliceFamily spliceFamily(String type) {
        if (type == null || !CLASS_MOD.containsKey(type))
            return null;
        return List.of("melee", "zaw").contains(type) ? WarframeRivenSpliceFamily.MELEE : WarframeRivenSpliceFamily.GUN;
    }

    /**
     * 判断是否存在参数。
     *
     * @param definition 定义
     * @param type 类型
     * @return 是否存在参数
     */
    private static boolean hasParameter(WarframeRivenAttributeDTO definition, String type) {
        return definition != null && definition.parameters().stream()
            .anyMatch(parameter -> (MOD_PATH + CLASS_MOD.get(type)).equals(parameter.rivenUniqueName()));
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
    private static Double base(WarframeRivenAttributeDTO definition, String type, Double disposition, Integer rank) {
        if (definition == null || type == null || !CLASS_MOD.containsKey(type) || disposition == null
            || !Double.isFinite(disposition) || disposition <= 0 || rank == null || rank < 0 || rank > MAX_RANK
            || "parry_angle".equals(definition.code()))
            return null;
        String classPath = MOD_PATH + CLASS_MOD.get(type);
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
    private static double factor(WarframeRivenInsightsQuery card, boolean negative) {
        if (negative)
            return card.positive().size() == 2 ? 0.495 : 0.75;
        if (card.negative().isEmpty())
            return card.positive().size() == 2 ? 0.99 : 0.75;
        return card.positive().size() == 2 ? 1.2375 : 0.9375;
    }

    /**
     * 计算或读取偏差。
     *
     * @param value 本次操作接收的值
     * @param neutral 中性权重
     * @param center {@code center}
     * @param negative 负面
     * @return 偏差
     */
    private static double deviation(double value, double neutral, double center, boolean negative) {
        return (Math.abs(value - neutral) / center - 1) * (negative ? -1 : 1);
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
        return definition == null ? code : unsignedEffectName(definition.effect());
    }
}
