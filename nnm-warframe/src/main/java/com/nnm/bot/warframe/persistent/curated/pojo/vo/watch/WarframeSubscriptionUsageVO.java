package com.nnm.bot.warframe.persistent.curated.pojo.vo.watch;

import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic;
import java.util.List;

/** 订阅功能说明图片的主题及示例。 */
public record WarframeSubscriptionUsageVO(String title, String usage, List<ExampleVO> chatExamples,
    List<ExampleVO> webExamples) {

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
        return new WarframeSubscriptionUsageVO(title, usage, chat, web);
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
