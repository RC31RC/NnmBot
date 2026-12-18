package com.nnm.bot.warframe.persistent.curated.pojo.dto.watch;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeArbitrationEfficiencyGrade;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeWatchErrorCode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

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
    private static final Pattern EFFICIENCY_GRADE =
        Pattern.compile("([a-z])\\s*级(?:\\s*(及?以上))?", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern FILTER_SEPARATOR = Pattern.compile("[\\s|｜]+", Pattern.UNICODE_CHARACTER_CLASS);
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
            if (joinedGrade.find() && joinedGrade.end() == input.length() && WarframeSubscriptionTopic
                .find(input.substring(0, joinedGrade.start())) == WarframeSubscriptionTopic.ARBITRATION) {
                topic = WarframeSubscriptionTopic.ARBITRATION;
                condition = joinedGrade.group();
            }
        }
        if (topic == null) {
            // 有明确纪元的紧凑表达可省略「裂缝」。空格在这里是组合条件的分隔符。
            String compact = FILTER_SEPARATOR.splitAsStream(input).collect(Collectors.joining());
            if (!input.contains("|") && !input.contains("｜")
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
        if (topic == WarframeSubscriptionTopic.ARBITRATION) {
            Matcher gradeSelection = EFFICIENCY_GRADE.matcher(input);
            if (gradeSelection.matches()) {
                WarframeArbitrationEfficiencyGrade grade =
                    WarframeArbitrationEfficiencyGrade.find(gradeSelection.group(1));
                if (grade == null)
                    return null;
                String watchKey = gradeSelection.group(2) == null ? ARBITRATION_GRADE : ARBITRATION_MIN_GRADE;
                return new WarframeSubscriptionSpecDTO(topic.getType(), watchKey, grade.code());
            }
            // 评级作为独立条件提交，避免在多个节点按「任一命中」时被误解为同时满足评级。
            if (gradeSelection.reset().find())
                return null;
        }
        if (topic == WarframeSubscriptionTopic.FISSURES && !input.contains("|") && !input.contains("｜")) {
            List<String> terms = FILTER_SEPARATOR.splitAsStream(input).toList();
            long modes = Arrays.stream(WarframeSubscriptionTopic.FissureMode.values())
                .filter(mode -> terms.contains(mode.name())).count();
            long missions = terms.stream().filter(WarframeSubscriptionTopic.Mission::known).count();
            if (modes > 1 || modes == 1 && missions > 1)
                return null;
            if (modes == 1 || missions == 1
                || terms.stream().anyMatch(WarframeSubscriptionTopic.FISSURE_TIERS::containsKey)
                    && WarframeSubscriptionTopic.FISSURE_TIERS.keySet().stream().filter(input::contains).count() == 1) {
                input = String.join("", terms);
            }
        }
        if (topic == WarframeSubscriptionTopic.FISSURES && (input.contains("|") || input.contains("｜")))
            input = input.replaceAll("(?U)\\s+", "");
        List<String> filters = FILTER_SEPARATOR.splitAsStream(input).filter(CharSequenceUtil::isNotBlank)
            .map(value -> value.toLowerCase(Locale.ROOT)).distinct().sorted().toList();
        if (filters.isEmpty() || filters.size() > 20 || filters.contains("*")
            || filters.stream().anyMatch(value -> value.length() > MAX_FILTER_LENGTH)) {
            return null;
        }
        return new WarframeSubscriptionSpecDTO(topic.getType(), FILTER, String.join("|", filters));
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
        if (minimum.compareTo(MAX_WEAPON_BONUS) > 0 || weapon.length() > MAX_FILTER_LENGTH || weapon.contains("|")
            || "*".equals(weapon)) {
            return null;
        }
        String normalized = minimum.stripTrailingZeros().toPlainString();
        return new WarframeSubscriptionSpecDTO(topic.getType(), WEAPON_BONUS,
            weapon.isEmpty() ? normalized : normalized + "|" + weapon);
    }
}
