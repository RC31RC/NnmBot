package com.nnm.bot.admin.pojo.dto.bot.group;

import com.nnm.bot.core.channel.runtime.BotConnectionPlacementCoordinator.Move;
import java.util.List;

public record BotGroupBindingPreviewDTO(boolean requiresConfirmation, String confirmationToken, List<Move> moves) {
    /**
     * 返回{@code unchanged}。
     *
     * @return 机器人业务群绑定预览
     */
    public static BotGroupBindingPreviewDTO unchanged() {
        return new BotGroupBindingPreviewDTO(false, null, List.of());
    }
}
