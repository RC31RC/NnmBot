package com.nnm.bot.warframe.persistent.curated.pojo.dto.watch;

import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeWatchErrorCode;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 菜单只携带当前选择路径，最终提交和手工输入使用同一订阅规格。 */
public record WarframeSubscriptionCommandDTO(WarframeSubscriptionSpecDTO spec, Long ruleId, List<String> path,
    int page) {
    private static final Pattern PAGE = Pattern.compile("(?:^| )第([1-9][0-9]{0,5})页$");
    private static final Pattern RULE = Pattern.compile("#([1-9][0-9]{0,18})");

    /**
     * 还原群聊命令，保留任选分隔符、最低评级与武器阈值。动作只携带条件，不携带订阅者身份。 无法精确往返的非标准规则只展示，不能退化为主题通配操作。
     */
    public static String commandArguments(WarframeGroupWatchRuleDTO rule) {
        WarframeSubscriptionTopic topic = WarframeSubscriptionTopic.find(rule.getWatchType());
        if (topic == null || !topic.isConfigurable() || topic.isWebOnly())
            return null;
        String value = rule.getWatchValue();
        String condition = switch (rule.getWatchKey()) {
            case WarframeSubscriptionSpecDTO.ARBITRATION_GRADE -> value + "级";
            case WarframeSubscriptionSpecDTO.ARBITRATION_MIN_GRADE -> value + "级及以上";
            case WarframeSubscriptionSpecDTO.WEAPON_BONUS -> value.replace('|', ' ');
            default -> "*".equals(value) ? "" : value;
        };
        String arguments = (topic.getLabel() + " " + condition).strip();
        if (arguments.chars().anyMatch(Character::isISOControl))
            return null;
        WarframeSubscriptionSpecDTO original =
            new WarframeSubscriptionSpecDTO(rule.getWatchType(), rule.getWatchKey(), value);
        try {
            return original.equals(WarframeSubscriptionCommandDTO.parse(arguments, false).spec()) ? arguments : null;
        } catch (BusinessException invalid) {
            return null;
        }
    }

    /** 只在取消命令识别规则编号，翻页和选择路径都不产生写操作。 */
    public static WarframeSubscriptionCommandDTO parse(String arguments, boolean cancel) {
        String text = Objects.toString(arguments, "").strip().replaceAll("(?U)\\s+", " ");
        Matcher rule = RULE.matcher(text);
        if (cancel && rule.matches()) {
            String id = rule.group(1);
            BusinessAssert.isTrue(id.length() < 19 || id.compareTo(Long.toString(Long.MAX_VALUE)) <= 0,
                WarframeWatchErrorCode.SUBSCRIPTION_CONDITION_INVALID);
            return new WarframeSubscriptionCommandDTO(null, Long.valueOf(id), List.of(), 1);
        }
        Matcher page = PAGE.matcher(text);
        int number = 1;
        if (page.find()) {
            number = Integer.parseInt(page.group(1));
            text = text.substring(0, page.start());
        }
        if (text.isEmpty() || !cancel && (text.equals("选择") || text.startsWith("选择 "))) {
            List<String> path = text.length() <= 2 ? List.of() : List.of(text.substring(3).split(" "));
            return new WarframeSubscriptionCommandDTO(null, null, path, number);
        }
        BusinessAssert.isTrue(number == 1, WarframeWatchErrorCode.SUBSCRIPTION_CONDITION_INVALID);
        return new WarframeSubscriptionCommandDTO(WarframeSubscriptionSpecDTO.parse(text), null, List.of(), 1);
    }
}
