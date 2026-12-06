package com.nnm.bot.warframe.persistent.curated.pojo.dto.watch;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 将命令和管理端的筛选输入转换为同一套可持久化条件。 */
public record WarframeSubscriptionSpecDTO(String type, String key, String value) {
    public static final String FILTER = "filter";
    public static final String WEAPON_BONUS = "bonusPercent";

    private static final Pattern PERCENT_AND_WEAPON = Pattern.compile("^(\\d{1,3}(?:\\.\\d{1,2})?)[%％]?(?:\\s+(.+))?$");
    private static final Pattern COMMAND = Pattern.compile("^([^\\d\\s]+)\\s*(.*)$");
    private static final BigDecimal MAX_WEAPON_BONUS = BigDecimal.valueOf(60);
    private static final int MAX_INPUT_LENGTH = 500;
    private static final int MAX_FILTER_LENGTH = 100;

    /**
     * 解析群聊订阅命令的主题及条件。
     *
     * @param arguments 命令触发词之后的参数。
     * @return 有效的命令条件，参数无效或主题仅允许在后台配置时为空。
     */
    public static WarframeSubscriptionSpecDTO parse(String arguments) {
        String input = CharSequenceUtil.trim(CharSequenceUtil.emptyIfNull(arguments));
        if (input.length() > MAX_INPUT_LENGTH) {
            return null;
        }
        Matcher matcher = COMMAND.matcher(input);
        if (!matcher.matches()) {
            return null;
        }
        WarframeSubscriptionTopic topic = WarframeSubscriptionTopic.find(matcher.group(1));
        if (topic == null || !topic.isConfigurable() || topic.isWebOnly()) {
            return null;
        }
        return fromSelection(topic.getType(), matcher.group(2));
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
        if (!topic.isFilterable()) {
            return null;
        }
        List<String> filters = Arrays.stream(input.split("[\\s|｜]+")).filter(CharSequenceUtil::isNotBlank)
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
            if (!value.matches()) {
                return null;
            }
            percent = value.group(1);
            weapon = CharSequenceUtil.emptyIfNull(value.group(2)).strip().toLowerCase(Locale.ROOT);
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
