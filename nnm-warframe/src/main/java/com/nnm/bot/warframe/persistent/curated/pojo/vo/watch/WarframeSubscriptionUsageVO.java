package com.nnm.bot.warframe.persistent.curated.pojo.vo.watch;

import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeGroupWatchRuleDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionSpecDTO;
import java.util.List;

/** 订阅功能说明图片的主题及示例。 */
public record WarframeSubscriptionUsageVO(String title, String usage, List<ExampleVO> chatExamples,
    List<ExampleVO> webExamples, String sectionTitle) {

    /** 消息中的规则名称必须与订阅列表一致，不用当次命中的任务反推筛选条件。 */
    public static String ruleLabel(WarframeGroupWatchRuleDTO rule) {
        WarframeSubscriptionTopic topic = WarframeSubscriptionTopic.find(rule.getWatchType());
        String name = topic == null ? rule.getWatchType() : topic.getNotificationLabel();
        String condition = condition(rule);
        return condition.isBlank() ? name : name + " · " + condition;
    }

    /** 区分通配条件、武器加成、仲裁评级和任选条件。 */
    public static String condition(WarframeGroupWatchRuleDTO rule) {
        String value = rule.getWatchValue();
        WarframeSubscriptionTopic topic = WarframeSubscriptionTopic.find(rule.getWatchType());
        if ("*".equals(value)) {
            if (topic == null)
                return "全部";
            return switch (topic) {
                case HEX_CACHES -> "所有补给箱任务";
                case CAVIA, HOLDFASTS, HEX_BOUNTIES -> "最高档歼灭";
                case INVASIONS -> "特殊奖励";
                case FISSURES -> "普通、钢铁、九重天全部任务";
                default -> topic.isFilterable() ? "全部" : "";
            };
        }
        return switch (rule.getWatchKey()) {
            case WarframeSubscriptionSpecDTO.ARBITRATION_GRADE -> value + "级";
            case WarframeSubscriptionSpecDTO.ARBITRATION_MIN_GRADE -> value + "级及以上";
            case WarframeSubscriptionSpecDTO.WEAPON_BONUS -> {
                String[] parts = value.split("[|]", 2);
                yield (parts.length == 2 ? parts[1] + " " : "") + "加成 ≥ " + parts[0] + "%";
            }
            default -> value.replace("|", " 或 ");
        };
    }

    /**
     * 从当前可配置主题构建一份说明数据，群聊示例沿用本次命中词。
     *
     * @param title 说明标题
     * @param commandAlias 当前命令触发词
     * @param usage 命令参数说明
     * @return 订阅或取消订阅说明的完整内容
     */
    public static WarframeSubscriptionUsageVO fromTopics(String title, String commandAlias, String usage) {
        List<WarframeSubscriptionTopic> topics = WarframeSubscriptionTopic.configurableTopics();
        List<ExampleVO> chat = topics.stream().filter(topic -> !topic.isWebOnly())
            .map(
                topic -> new ExampleVO(topic.getLabel(), commandAlias + " " + arguments(topic), topic.getDescription()))
            .toList();
        List<ExampleVO> web = topics.stream().filter(WarframeSubscriptionTopic::isWebOnly).map(
            topic -> new ExampleVO(topic.getNotificationLabel(), topic.getExampleArguments(), topic.getDescription()))
            .toList();
        return new WarframeSubscriptionUsageVO(title, usage, chat, web, "群聊命令示例");
    }

    /**
     * 返回参数。
     *
     * @param topic {@code topic}
     * @return 参数文本
     */
    private static String arguments(WarframeSubscriptionTopic topic) {
        String condition = topic.getExampleArguments();
        return condition.isEmpty() ? topic.getLabel() : topic.getLabel() + " " + condition;
    }

    /** 说明图片中一个主题的可复制命令或后台筛选示例。 */
    public record ExampleVO(String label, String example, String description) {
    }
}
