package com.nnm.bot.core.qqofficial.message.outbound;

import com.nnm.bot.core.messaging.model.BotMarkdownMessage;
import com.nnm.bot.core.messaging.model.BotMemberMention;
import com.nnm.bot.core.messaging.model.BotMessagePart;
import java.util.regex.Pattern;
import org.springframework.web.util.HtmlUtils;

/** 官方群的主动提醒和被动回复使用相同的 Markdown 提及语法。 */
final class QqOfficialMemberMarkdown {
    private static final String MEMBER_MENTION = "<qqbot-at-user id=\"%s\" />";
    private static final Pattern MARKDOWN_PUNCTUATION = Pattern.compile("[\\\\`*_{}\\[\\]()#+.!|~=-]");

    /** 不持有会话状态。 */
    private QqOfficialMemberMarkdown() {}

    /** 插入 OpenID 前按属性值转义，正文不能构造提及。 */
    static String tag(String openid) {
        return MEMBER_MENTION.formatted(HtmlUtils.htmlEscape(openid));
    }

    /** 保留原文的标点和换行含义。 */
    static String escape(String text) {
        return MARKDOWN_PUNCTUATION.matcher(HtmlUtils.htmlEscape(text)).replaceAll("\\\\$0");
    }

    /** 明确提及位置才展开，未绑定时不向其他渠道显示群成员账号。 */
    static BotMessagePart render(BotMessagePart part) {
        if (!(part instanceof BotMessagePart.Text text) || text.mentions().isEmpty())
            return part;
        StringBuilder body = new StringBuilder();
        BotMemberMention.render(text.content(), text.mentions(),
            value -> body.append(escape(value).replace("\n", "  \n")), member -> {
                if (member.memberOpenid() == null || member.memberOpenid().isBlank())
                    return false;
                body.append(tag(member.memberOpenid()));
                return true;
            });
        return new BotMessagePart.Markdown(BotMarkdownMessage.content(body.toString()), text.content());
    }
}
