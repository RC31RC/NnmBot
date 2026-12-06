package com.nnm.bot.core.group.service;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.core.group.constant.GroupPointConstants.TransactionType;
import com.nnm.bot.core.plugin.constant.SystemCommandCodes;
import com.nnm.bot.core.group.pojo.dto.PointBalanceDTO;
import com.nnm.bot.core.group.pojo.dto.PointChangeResultDTO;
import com.nnm.bot.core.group.pojo.dto.PointOperationDTO;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.plugin.api.CommandDescriptor;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.group.pojo.vo.PointCommandVO;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * 集中定义命令积分的幂等和响应规则，避免特殊命令把记账逻辑带回插件。
 */
@Component
public class CommandPointPolicy {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    /**
     * 返回消耗积分幂等键。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param descriptor 描述符
     * @param groupId 群组标识
     * @param memberId 群成员标识
     * @return 对应的消耗积分幂等键
     */
    public String costIdempotencyKey(BotMessageContext context, CommandDescriptor descriptor, long groupId,
        long memberId) {
        return messageIdempotencyKey(TransactionType.COMMAND_COST, context, descriptor, groupId, memberId);
    }

    /**
     * 返回奖励幂等键。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param descriptor 描述符
     * @param groupId 群组标识
     * @param memberId 群成员标识
     * @return 对应的奖励幂等键
     */
    public String rewardIdempotencyKey(BotMessageContext context, CommandDescriptor descriptor, long groupId,
        long memberId) {
        if (isSignIn(descriptor)) {
            // 签到是按业务日期幂等；其他奖励按消息或调用身份幂等。
            return TransactionType.SIGN_IN.name() + ":" + groupId + ":" + memberId + ":" + LocalDate.now(BUSINESS_ZONE);
        }
        return messageIdempotencyKey(TransactionType.COMMAND_REWARD, context, descriptor, groupId, memberId);
    }

    /**
     * 判断当前策略是否{@code allows}{@code Repeated}奖励。
     *
     * @param descriptor 描述符
     * @return 当前策略是否{@code allows}{@code Repeated}奖励
     */
    public boolean allowsRepeatedReward(CommandDescriptor descriptor) {
        return isSignIn(descriptor);
    }

    /**
     * 返回奖励操作。
     *
     * @param groupId 群组标识
     * @param memberId 群成员标识
     * @param descriptor 描述符
     * @param rewardPoints 奖励积分
     * @param idempotencyKey 幂等键
     * @return 积分操作
     */
    public PointOperationDTO rewardOperation(long groupId, long memberId, CommandDescriptor descriptor,
        long rewardPoints, String idempotencyKey) {
        boolean signIn = isSignIn(descriptor);
        return new PointOperationDTO(groupId, memberId, descriptor.code(),
            signIn ? TransactionType.SIGN_IN : TransactionType.COMMAND_REWARD, rewardPoints, idempotencyKey,
            signIn ? "群组签到" : "命令成功奖励");
    }

    /**
     * 完成奖励。
     *
     * @param descriptor 描述符
     * @param result 当前操作使用的命令结果
     * @param change {@code change}
     * @return 包含业务状态和待回复内容的命令结果
     */
    public CommandResult completeReward(CommandDescriptor descriptor, CommandResult result,
        PointChangeResultDTO change) {
        if (!isSignIn(descriptor)) {
            return result;
        }
        PointBalanceDTO balance = change.balance();
        PointCommandVO pointCommand = new PointCommandVO(balance.points(), balance.totalEarned(), balance.totalSpent());
        String text = change.applied() ? "签到成功，当前积分：" + balance.points() : "今天已经签到，当前积分：" + balance.points();
        ArrayList<ReplyBlock> blocks = new ArrayList<>(result.blocks());
        if (blocks.getFirst() instanceof ReplyBlock.Text)
            blocks.set(0, new ReplyBlock.Text(text));
        else
            blocks.addFirst(new ReplyBlock.Text(text));
        int htmlDataIndex = -1;
        for (int i = 0; i < blocks.size(); i++) {
            if (blocks.get(i) instanceof ReplyBlock.HtmlData<?>) {
                htmlDataIndex = i;
                break;
            }
        }
        if (htmlDataIndex < 0)
            blocks.add(new ReplyBlock.HtmlData<>(pointCommand));
        else
            blocks.set(htmlDataIndex, new ReplyBlock.HtmlData<>(pointCommand));
        return result.withBlocks(blocks);
    }

    /**
     * 返回消息幂等键。
     *
     * @param type 类型
     * @param botMessageContext 机器人消息上下文
     * @param descriptor 描述符
     * @param groupId 群组标识
     * @param memberId 群成员标识
     * @return 对应的消息幂等键
     */
    private String messageIdempotencyKey(TransactionType type, BotMessageContext botMessageContext,
        CommandDescriptor descriptor, long groupId, long memberId) {
        String eventId = botMessageContext.messageId();
        if (CharSequenceUtil.isBlank(eventId)) {
            // 没有平台事件身份时，不把相同文本永久当成同一条消息。
            eventId = botMessageContext.invocationId();
        }
        String key = type + ":" + groupId + ":" + memberId + ":" + botMessageContext.platform().name() + ":"
            + descriptor.code() + ":" + eventId;
        if (key.length() <= 160) {
            return key;
        }
        String digest = UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)).toString();
        return type + ":" + groupId + ":" + memberId + ":" + digest;
    }

    /**
     * 判断签到是否成立。
     *
     * @param descriptor 描述符
     * @return 签到是否成立
     */
    private boolean isSignIn(CommandDescriptor descriptor) {
        return SystemCommandCodes.SIGN_IN.equalsIgnoreCase(descriptor.code());
    }
}
