package com.nnm.bot.core.plugin.api;

import com.nnm.bot.core.messaging.constant.BotMessageConstants.CommandDisplay;
import com.nnm.bot.core.messaging.model.RelatedCommand;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 以本次查询的记录数求页界，结果缩短时回到最后一页，不在实例间保存会话。 */
public record CommandPage(int number, int total, int start, int end) {

    private static final Pattern PAGE_SUFFIX = Pattern.compile("(?U)\\s+第([1-9][0-9]{0,5})页$");

    /** 只识别独立的末尾页码，不拆分中间的搜索词。 */
    public static String withoutSuffix(String message) {
        return message.endsWith("页") ? PAGE_SUFFIX.matcher(message).replaceFirst("") : message;
    }

    /** 原始消息保留页码，插件收到的业务参数已经由注册表剥离页码。 */
    public static int requested(CommandInvocation invocation) {
        Matcher suffix = PAGE_SUFFIX.matcher(invocation.context().message().strip());
        return suffix.find() ? Integer.parseInt(suffix.group(1)) : 1;
    }

    /** 返回从零开始、右端不包含的列表区间。 */
    public static CommandPage select(CommandInvocation invocation, int size, int pageSize) {
        int total = Math.max(1, Math.ceilDiv(size, pageSize));
        int number = Math.min(requested(invocation), total);
        int start = (number - 1) * pageSize;
        return new CommandPage(number, total, start, start + Math.min(size - start, pageSize));
    }

    /** 翻页仅替换页码，业务方决定保留哪些筛选。核心出站时再从当前配置解析目标触发词。 */
    public static List<RelatedCommand> navigation(String code, String filters, int current, int total) {
        String prefix = filters.isBlank() ? "" : filters + " ";
        List<RelatedCommand> commands = new ArrayList<>(2);
        if (current > 1)
            RelatedCommand.query(code, "上一页", CommandDisplay.OPTIONAL, prefix + "第" + (current - 1) + "页")
                .ifPresent(commands::add);
        if (current < total)
            RelatedCommand.query(code, "下一页", CommandDisplay.OPTIONAL, prefix + "第" + (current + 1) + "页")
                .ifPresent(commands::add);
        return List.copyOf(commands);
    }
}
