package com.nnm.bot.core.qqofficial.message.context;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.messaging.constant.BotMessageScope;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.qqsdk.constant.QqOfficialChatType;
import com.nnm.bot.qqsdk.constant.QqOfficialGatewayEventType;
import com.nnm.bot.qqsdk.gateway.dto.QqOfficialEventPayloadDTO.InteractionDTO;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Optional;

/** QQ 群按钮走 Gateway 回调，构造相同的命令输入及事件 ID 回复上下文。 */
public final class QqOfficialCommandInteraction {
    private static final String COMMAND_PREFIX = "nnm:command:";
    private static final int BUTTON_EVENT = 11;

    /** 此类型通过静态成员使用，无需创建实例。 */
    private QqOfficialCommandInteraction() {}

    /** @param command 插件声明的命令文本，回调时按实际点击者鉴权；@return 回调数据。 */
    public static String encode(String command) {
        return COMMAND_PREFIX + command;
    }

    /**
     * 核验机器人、群及按钮事件后，按实际点击者生成命令输入。
     *
     * @param appId Gateway 正在接收事件的 AppID
     * @param accountId NnmBot 渠道账号
     * @param eventId Gateway 外层事件 ID，供后续发送被动回复
     * @param event QQ 按钮回调
     * @param raw 官方事件原文
     * @return 独立渠道来源，未知事件为空
     */
    public static Optional<BotMessageContext> from(String appId, String accountId, String eventId, InteractionDTO event,
        String raw) {
        if (event == null || !appId.equals(event.applicationId()) || !"group".equals(event.scene())
            || !Integer.valueOf(1).equals(event.chatType()) || !Integer.valueOf(BUTTON_EVENT).equals(event.type())
            || CharSequenceUtil.hasBlank(eventId, event.id(), event.groupOpenid(), event.groupMemberOpenid(),
                event.timestamp())
            || event.data() == null || event.data().resolved() == null
            || !Integer.valueOf(BUTTON_EVENT).equals(event.data().type()))
            return Optional.empty();
        String data = event.data().resolved().buttonData();
        if (data == null || !data.startsWith(COMMAND_PREFIX))
            return Optional.empty();
        String command = data.substring(COMMAND_PREFIX.length());
        if (CharSequenceUtil.isBlank(command) || command.length() > 2048
            || command.chars().anyMatch(Character::isISOControl))
            return Optional.empty();
        Instant occurred;
        try {
            occurred = OffsetDateTime.parse(event.timestamp()).toInstant();
        } catch (DateTimeParseException invalid) {
            return Optional.empty();
        }
        QqOfficialMessageSource qqOfficialMessageSource =
            new QqOfficialMessageSource(QqOfficialGatewayEventType.INTERACTION_CREATE.name(), QqOfficialChatType.GROUP,
                event.groupOpenid(), event.id(), appId, raw, occurred, eventId);
        return Optional.of(BotMessageContext.of(BotPlatform.QQ_OFFICIAL, BotMessageScope.GROUP, accountId,
            event.groupMemberOpenid(), event.groupOpenid(), event.id(), raw, command, qqOfficialMessageSource));
    }
}
