package com.nnm.bot.core.plugin.api;

import com.nnm.bot.core.plugin.constant.CommandPresentationConstants;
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

    /** 保留触发别名和原筛选条件，让翻页仍经过常规命令准入与权限校验。 */
    public List<ReplyAction> navigation(CommandInvocation invocation) {
        String query = (invocation.matchedAlias() + " " + invocation.arguments()).strip();
        // 不能截掉筛选条件；超长或多行输入改由调用方展示手工翻页提示。
        if ((query + " 第" + total + "页").length() > CommandPresentationConstants.MAX_RELATED_ACTION_TEXT_LENGTH
            || query.chars().anyMatch(Character::isISOControl))
            return List.of();
        List<ReplyAction> actions = new ArrayList<>(2);
        if (number > 1)
            actions.add(new ReplyAction.Command("上一页", query + " 第" + (number - 1) + "页", false));
        if (number < total)
            actions.add(new ReplyAction.Command("下一页", query + " 第" + (number + 1) + "页", false));
        return actions;
    }
}
