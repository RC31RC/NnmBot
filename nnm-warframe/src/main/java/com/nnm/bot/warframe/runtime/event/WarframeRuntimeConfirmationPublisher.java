package com.nnm.bot.warframe.runtime.event;

import com.nnm.bot.warframe.mq.message.runtime.vendor.WarframeVendorObservationMessage;
import com.nnm.bot.warframe.mq.message.runtime.worldstate.WarframeDescendiaRewardSelectionMessage;
import com.nnm.bot.warframe.runtime.pojo.dto.vendor.WarframeVendorObservationDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.DescendiaRewardSelectionDTO;
import io.github.rdt.queue.RdtMessageSendManager;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** 广播人工运行时确认，让每个实例保留同一轮的同一份投影。 */
@Component
@Slf4j
public class WarframeRuntimeConfirmationPublisher {
    @Resource
    private RdtMessageSendManager messages;

    /**
     * @param observation 玄骸商人本轮人工确认。
     */
    public void publishVendorObservation(WarframeVendorObservationDTO observation) {
        try {
            messages.send(new WarframeVendorObservationMessage(observation));
        } catch (RuntimeException exception) {
            log.warn("玄骸武器确认已写入本实例，但跨实例广播失败 vendor={} round={} weapon={}", observation.vendor(), observation.round(),
                observation.weaponKey(), exception);
        }
    }

    /**
     * @param selection 沉沦之地本周楼层奖励确认。
     */
    public void publishDescendiaSelection(DescendiaRewardSelectionDTO selection) {
        try {
            messages.send(new WarframeDescendiaRewardSelectionMessage(selection));
        } catch (RuntimeException exception) {
            log.warn("沉沦之地确认已写入本实例，但跨实例广播失败 week={} floor={} difficulty={}", selection.week(), selection.floor(),
                selection.difficulty(), exception);
        }
    }
}
