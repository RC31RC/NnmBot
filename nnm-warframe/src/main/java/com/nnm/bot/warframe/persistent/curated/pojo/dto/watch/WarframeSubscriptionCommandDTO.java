package com.nnm.bot.warframe.persistent.curated.pojo.dto.watch;

import com.nnm.bot.common.validation.BusinessAssert;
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
