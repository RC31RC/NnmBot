package com.nnm.bot.core.messaging.model;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** 仅由已核实的本群身份产生，正文使用可读角色名，不能从用户输入解析出新的提及。 */
public record BotMemberMention(int start, int end, String qqId, String memberOpenid) {
    /** 按原文位置交替输出正文和提及。当前渠道缺少对应身份时保留角色名。 */
    public static void render(String content, List<BotMemberMention> mentions, Consumer<String> text,
        Predicate<BotMemberMention> mention) {
        int cursor = 0;
        for (BotMemberMention member : mentions) {
            if (member.start() > cursor)
                text.accept(content.substring(cursor, member.start()));
            if (!mention.test(member))
                text.accept(content.substring(member.start(), member.end()));
            cursor = member.end();
        }
        if (cursor < content.length())
            text.accept(content.substring(cursor));
    }
}
