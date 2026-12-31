package com.nnm.bot.warframe.persistent.curated.pojo.dto.watch;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.warframe.runtime.constant.WarframeArbitrationEfficiencyGrade;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeWatchErrorCode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 将命令和管理端的筛选输入转换为同一套可持久化条件。 */
public record WarframeSubscriptionSpecDTO(String type, String key, String value) {
    public static final String FILTER = "filter";
    public static final String WEAPON_BONUS = "bonusPercent";
    public static final String ARBITRATION_GRADE = "efficiencyGrade";
    public static final String ARBITRATION_MIN_GRADE = "minimumEfficiencyGrade";

    private static final Pattern PERCENT_AND_WEAPON =
        Pattern.compile("(?<!\\S)([0-9]{1,3}(?:\\.[0-9]{1,2})?)[%％]?(?!\\S)", Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern COMMAND =
        Pattern.compile("^([^\\d\\s]+)\\s*(.*)$", Pattern.UNICODE_CHARACTER_CLASS | Pattern.DOTALL);
    private static final Pattern EFFICIENCY_GRADE = Pattern.compile("([a-z])\\s*级(?:\\s*(及?以上))?(?:的(?=\\p{IsHan}))?",
        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern ALTERNATIVE = Pattern.compile("(?iu)[|｜、或]|\\bor\\b");
    private static final Pattern CONJUNCTION = Pattern.compile("(?U)\\s*[&＆+＋]\\s*|\\s+");
    private static final int MAX_TERMS = 20;
    private static final BigDecimal MAX_WEAPON_BONUS = BigDecimal.valueOf(60);
    private static final int MAX_INPUT_LENGTH = 500;
    private static final int MAX_FILTER_LENGTH = 100;

    /**
     * 解析群聊订阅命令的主题及条件。
     *
     * @param arguments 命令触发词之后的参数。
     * @return 可用于建立或取消规则的条件，仅缺少参数时为空。
     * @throws BusinessException 主题不支持群聊操作或条件无效。
     */
    public static WarframeSubscriptionSpecDTO parse(String arguments) {
        String input = CharSequenceUtil.trim(CharSequenceUtil.emptyIfNull(arguments));
        if (input.isEmpty()) {
            return null;
        }
        BusinessAssert.isTrue(input.length() <= MAX_INPUT_LENGTH,
            WarframeWatchErrorCode.SUBSCRIPTION_CONDITION_INVALID);
        Matcher command = COMMAND.matcher(input);
        boolean matched = command.matches();
        WarframeSubscriptionTopic topic = matched ? WarframeSubscriptionTopic.find(command.group(1)) : null;
        String condition = matched ? command.group(2) : input;
        // “扎里曼歼灭 天使”等紧凑命令先按最长地区名拆分，避免把六人组箱归入六人组。
        if (topic == null) {
            for (WarframeSubscriptionTopic candidate : WarframeSubscriptionTopic.configurableTopics()) {
                if (candidate.isBounty() && input.startsWith(candidate.getLabel())
                    && (topic == null || candidate.getLabel().length() > topic.getLabel().length())) {
                    topic = candidate;
                    condition = input.substring(candidate.getLabel().length()).strip();
                }
            }
        }
        if (topic == null) {
            List<String> parts = new ArrayList<>(List.of(input.split("[\\s　]+")));
            for (int index = 0; index < parts.size(); index++) {
                WarframeSubscriptionTopic candidate = WarframeSubscriptionTopic.find(parts.get(index));
                if (candidate != null && candidate.isConfigurable()) {
                    topic = candidate;
                    parts.remove(index);
                    condition = String.join(" ", parts);
                    break;
                }
            }
        }
        if (topic == null) {
            Matcher joinedGrade = EFFICIENCY_GRADE.matcher(input);
            if (joinedGrade.find() && WarframeSubscriptionTopic
                .find(input.substring(0, joinedGrade.start())) == WarframeSubscriptionTopic.ARBITRATION) {
                topic = WarframeSubscriptionTopic.ARBITRATION;
                condition = input.substring(joinedGrade.start());
            }
        }
        if (topic == null) {
            // 有明确纪元的紧凑表达可省略「裂缝」。空格在这里是组合条件的分隔符。
            String compact = input.replaceAll("(?U)\\s+", "");
            if (!input.contains("|") && !input.contains("｜") && !compact.contains("裂隙")
                && WarframeSubscriptionTopic.FISSURE_TIERS.keySet().stream().anyMatch(compact::contains)) {
                topic = WarframeSubscriptionTopic.FISSURES;
                condition = compact.replaceFirst("裂缝", "");
            }
        }
        BusinessAssert.isTrue(topic != null && topic.isConfigurable(),
            WarframeWatchErrorCode.CHAT_SUBSCRIPTION_TOPIC_UNSUPPORTED);
        BusinessAssert.isFalse(topic.isWebOnly(), WarframeWatchErrorCode.CHAT_SUBSCRIPTION_TOPIC_WEB_ONLY);
        return BusinessAssert.notNull(fromSelection(topic.getType(), condition),
            WarframeWatchErrorCode.SUBSCRIPTION_CONDITION_INVALID);
    }

    /**
     * 构造指定主题的订阅。
     *
     * @param type 订阅类型编码。
     * @param condition 可选的任务、节点、奖励或最低加成及武器名称。
     * @return 有效的持久化条件，无效时为空。
     */
    public static WarframeSubscriptionSpecDTO fromSelection(String type, String condition) {
        WarframeSubscriptionTopic topic = WarframeSubscriptionTopic.find(type);
        String input = CharSequenceUtil.trim(CharSequenceUtil.emptyIfNull(condition));
        if (topic == null || !topic.isConfigurable() || input.length() > MAX_INPUT_LENGTH) {
            return null;
        }
        if (ALTERNATIVE.matcher(input).find())
            return null;
        if (topic.getDefaultBonus() != null) {
            return weapon(topic, input);
        }
        if (input.isEmpty() || "*".equals(input)) {
            return topic.isWebOnly() ? null : new WarframeSubscriptionSpecDTO(topic.getType(), FILTER, "*");
        }
        if (topic.isBounty() && input.matches(".*[0-9]+-[0-9]+级.*"))
            return null;
        if (!topic.isFilterable()) {
            return null;
        }
        // 先将紧凑的评级词与星图条件分开，评级本身允许“B 级 及以上”这样的空格。
        if (topic == WarframeSubscriptionTopic.ARBITRATION)
            input = EFFICIENCY_GRADE.matcher(input).replaceAll(" $1级$2 ").strip();
        // 一条规则只描述一次事件。先拒绝空条件和混合通配符，再为创建、按钮及取消生成相同的键。
        String[] terms = CONJUNCTION.split(input.toLowerCase(Locale.ROOT), -1);
        if (terms.length > MAX_TERMS || Arrays.stream(terms)
            .anyMatch(term -> term.isBlank() || term.contains("*") || term.length() > MAX_FILTER_LENGTH))
            return null;
        if (topic == WarframeSubscriptionTopic.ARBITRATION)
            return arbitration(terms);
        if (topic == WarframeSubscriptionTopic.FISSURES)
            return mission(topic, terms);
        // 只有带任务类型的地区才拆紧凑写法。开放地形按任务名原词筛选，不能把标题拆成任务和目标。
        List<String> keywords = new ArrayList<>(Arrays.asList(terms));
        if (topic == WarframeSubscriptionTopic.HOLDFASTS || topic == WarframeSubscriptionTopic.CAVIA
            || topic == WarframeSubscriptionTopic.HEX_BOUNTIES || topic == WarframeSubscriptionTopic.HEX_CACHES) {
            String first = keywords.getFirst();
            WarframeMissionFilterDTO combined = WarframeMissionFilterDTO.parse(first, false);
            if (!combined.mission().isEmpty() && !combined.location().isEmpty()) {
                keywords.set(0, combined.mission());
                keywords.add(combined.location());
            }
        }
        // 赏金和入侵都要求每个关键词命中同一条候选事件。排序让任务类型优先展示。
        List<String> ordered = keywords.stream().distinct()
            .sorted(Comparator.comparing((String term) -> !WarframeBountyFilterDTO.isMission(term))
                .thenComparing(Comparator.naturalOrder()))
            .toList();
        String value = String.join("&", ordered);
        if (ordered.size() > MAX_TERMS || value.length() > MAX_INPUT_LENGTH)
            return null;
        return new WarframeSubscriptionSpecDTO(topic.getType(), FILTER, value);
    }

    /** 单项评级和组合评级共用同一个键，后缀按星图规则规范化，输入顺序不影响取消。 */
    private static WarframeSubscriptionSpecDTO arbitration(String[] terms) {
        WarframeSubscriptionTopic topic = WarframeSubscriptionTopic.ARBITRATION;
        String gradeKey = null;
        String gradeCode = null;
        List<String> nodeTerms = new ArrayList<>();
        for (String term : terms) {
            Matcher selection = EFFICIENCY_GRADE.matcher(term);
            if (!selection.matches()) {
                nodeTerms.add(term);
                continue;
            }
            WarframeArbitrationEfficiencyGrade grade = WarframeArbitrationEfficiencyGrade.find(selection.group(1));
            if (grade == null || gradeKey != null)
                return null;
            gradeKey = selection.group(2) == null ? ARBITRATION_GRADE : ARBITRATION_MIN_GRADE;
            gradeCode = grade.code();
        }
        if (nodeTerms.isEmpty())
            return new WarframeSubscriptionSpecDTO(topic.getType(), gradeKey, gradeCode);
        WarframeSubscriptionSpecDTO node = mission(topic, nodeTerms.toArray(String[]::new));
        if (gradeKey == null || node == null)
            return node;
        return new WarframeSubscriptionSpecDTO(topic.getType(), gradeKey, gradeCode + "&" + node.value());
    }

    /** 星图条件每个维度只允许一个值。紧凑写法保持任务在地点前后均可识别。 */
    private static WarframeSubscriptionSpecDTO mission(WarframeSubscriptionTopic topic, String[] terms) {
        boolean fissure = topic == WarframeSubscriptionTopic.FISSURES;
        String mode = "";
        String tier = "";
        String mission = "";
        StringBuilder location = new StringBuilder();
        // 部分紧凑输入也逐段解析，避免把“钢铁虚空捕获 古纪”中的模式当成地点。
        for (String term : terms) {
            WarframeMissionFilterDTO part = WarframeMissionFilterDTO.parse(term, fissure);
            if (part.mode() != null) {
                if (!mode.isEmpty())
                    return null;
                mode = part.mode().name();
            }
            if (!part.tier().isEmpty()) {
                if (!tier.isEmpty())
                    return null;
                tier = part.tier();
            }
            if (!part.mission().isEmpty()) {
                if (!mission.isEmpty())
                    return null;
                mission = part.mission();
            }
            location.append(part.location());
        }
        String value = location + mission;
        if (fissure)
            value = terms.length == 1 ? terms[0] : mode + tier + mission + location;
        if (value.length() > MAX_FILTER_LENGTH
            || fissure && WarframeSubscriptionTopic.FISSURE_TIERS.keySet().stream().filter(value::contains).count() > 1)
            return null;
        return new WarframeSubscriptionSpecDTO(topic.getType(), FILTER, value);
    }

    /** 评级规则还可带一个星图条件，使用同一份解析结果做校验、回显与推送。 */
    public boolean hasGrade() {
        return ARBITRATION_GRADE.equals(key) || ARBITRATION_MIN_GRADE.equals(key);
    }

    /** 评级编码不含后续节点条件。 */
    public String gradeCode() {
        int separator = value.indexOf('&');
        return separator < 0 ? value : value.substring(0, separator);
    }

    /** 纯评级不限制星图，未指定评级时保留原星图条件。 */
    public String missionCondition() {
        if (!hasGrade())
            return value;
        int separator = value.indexOf('&');
        return separator < 0 ? "" : value.substring(separator + 1);
    }

    /** 按可重新提交的命令语法输出评级，回执另外标明组合关系。 */
    public String gradeCondition(String separator) {
        String label = gradeCode() + (ARBITRATION_MIN_GRADE.equals(key) ? "级及以上" : "级");
        String mission = missionCondition();
        return mission.isEmpty() ? label : label + separator + mission;
    }

    /**
     * 返回武器。
     *
     * @param topic {@code topic}
     * @param input 输入
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    private static WarframeSubscriptionSpecDTO weapon(WarframeSubscriptionTopic topic, String input) {
        String percent = topic.getDefaultBonus();
        String weapon = "";
        if (!input.isEmpty()) {
            Matcher value = PERCENT_AND_WEAPON.matcher(input);
            if (!value.find()) {
                return null;
            }
            percent = value.group(1);
            weapon = ((input.substring(0, value.start())).strip() + " " + input.substring(value.end()).strip()).strip()
                .toLowerCase(Locale.ROOT);
            if (value.find())
                return null;
        }
        BigDecimal minimum = new BigDecimal(percent);
        if (minimum.compareTo(MAX_WEAPON_BONUS) > 0 || weapon.length() > MAX_FILTER_LENGTH || weapon.contains("*")
            || weapon.matches(".*[&＆+＋].*")) {
            return null;
        }
        String normalized = minimum.stripTrailingZeros().toPlainString();
        return new WarframeSubscriptionSpecDTO(topic.getType(), WEAPON_BONUS,
            weapon.isEmpty() ? normalized : normalized + "|" + weapon);
    }
}
