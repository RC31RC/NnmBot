package com.nnm.bot.warframe.persistent.curated.pojo.vo.watch;

import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeGroupWatchRuleDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionSpecDTO;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** 订阅功能说明图片的主题及示例。 */
public record WarframeSubscriptionUsageVO(String title, String usage, List<ExampleVO> chatExamples,
    List<ExampleVO> webExamples, String sectionTitle, String subject) {

    private static final List<List<String>> FISSURE_PARTS =
        List.of(Arrays.stream(WarframeSubscriptionTopic.FissureMode.values()).map(Enum::name).toList(),
            List.copyOf(WarframeSubscriptionTopic.FISSURE_TIERS.keySet()),
            Arrays.stream(WarframeSubscriptionTopic.Mission.values()).map(Enum::name)
                .sorted(Comparator.comparingInt(String::length).reversed()).toList());

    /** 消息中的规则名称必须与订阅列表一致，不用当次命中的任务反推筛选条件。 */
    public static String ruleLabel(WarframeGroupWatchRuleDTO rule) {
        return describe(new WarframeSubscriptionSpecDTO(rule.getWatchType(), rule.getWatchKey(), rule.getWatchValue()));
    }

    /** 回执按实际执行的条件显示，列表和按钮共用同一份文案。 */
    public static String describe(WarframeSubscriptionSpecDTO spec) {
        WarframeSubscriptionTopic topic = WarframeSubscriptionTopic.find(spec.type());
        String name = topic == null ? spec.type() : topic.getNotificationLabel();
        String condition = condition(spec, topic);
        return condition.isBlank() ? name : name + " · " + condition;
    }

    /** 区分通配条件、武器加成、仲裁评级和组合条件。 */
    private static String condition(WarframeSubscriptionSpecDTO spec, WarframeSubscriptionTopic topic) {
        String value = spec.value();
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
        if (WarframeSubscriptionSpecDTO.FILTER.equals(spec.key()) && (value.contains("|") || value.contains("｜")))
            return "多选条件已失效，请取消后分别订阅";
        if (topic == WarframeSubscriptionTopic.FISSURES)
            return fissureLabel(value);
        return switch (spec.key()) {
            case WarframeSubscriptionSpecDTO.ARBITRATION_GRADE, WarframeSubscriptionSpecDTO.ARBITRATION_MIN_GRADE ->
                spec.gradeCondition(" · ");
            case WarframeSubscriptionSpecDTO.WEAPON_BONUS -> {
                String[] parts = value.split("[|]", 2);
                yield (parts.length == 2 ? parts[1] + " " : "") + "加成 ≥ " + parts[0] + "%";
            }
            default -> value.replace("&", " · ");
        };
    }

    /** 仅拆分从左至右可确认的模式、纪元和任务。剩余地点原样保留，不改写匹配条件。 */
    private static String fissureLabel(String value) {
        List<String> parts = new ArrayList<>();
        String remaining = value;
        for (List<String> terms : FISSURE_PARTS) {
            for (String term : terms) {
                if (remaining.startsWith(term)) {
                    parts.add(term);
                    remaining = remaining.substring(term.length());
                    break;
                }
            }
        }
        if (!remaining.isEmpty())
            parts.add(remaining);
        return String.join(" · ", parts);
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
        List<ExampleVO> chat =
            topics.stream().filter(topic -> !topic.isWebOnly()).sorted(Comparator.comparingInt(topic -> switch (topic) {
                case FISSURES -> 0;
                case ARBITRATION -> 1;
                default -> 2;
            })).map(topic -> new ExampleVO(topic.getLabel(), commandAlias + " " + arguments(topic),
                topic.getDescription(), null)).toList();
        List<ExampleVO> web = topics.stream().filter(WarframeSubscriptionTopic::isWebOnly)
            .map(topic -> new ExampleVO(topic.getNotificationLabel(), topic.getExampleArguments(),
                topic.getDescription(), null))
            .toList();
        return new WarframeSubscriptionUsageVO(title, usage, chat, web, "群聊命令示例", "");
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

    /** 个人订阅带通知状态，普通命令示例的通知状态为空。 */
    public record ExampleVO(String label, String example, String description, Boolean notifyEnabled) {
    }
}
