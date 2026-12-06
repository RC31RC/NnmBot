package com.nnm.bot.admin.pojo.vo.bot.group;

import com.nnm.bot.core.channel.runtime.BotConnectionPlacementCoordinator.Move;
import java.util.List;

public record BotGroupBindingPreviewVO(boolean requiresConfirmation, String confirmationToken, List<Move> moves) {
    /**
     * 返回{@code unchanged}。
     *
     * @return 机器人业务群绑定预览
     */
    public static BotGroupBindingPreviewVO unchanged() {
        return new BotGroupBindingPreviewVO(false, null, List.of());
    }
}
