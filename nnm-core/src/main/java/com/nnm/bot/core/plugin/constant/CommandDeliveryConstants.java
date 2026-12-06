package com.nnm.bot.core.plugin.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 同一业务域的稳定枚举；持久化值与 API 枚举字符串保持不变。 */
public final class CommandDeliveryConstants {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private CommandDeliveryConstants() {}

    public enum DeliveryStatus {
        ACCEPTED, REJECTED, UNKNOWN, NOT_SENT
    }

    @Getter
    @RequiredArgsConstructor
    public enum Outcome {
        SILENT("无回复内容"), COMPLETE("渠道已受理"), PARTIAL("渠道仅受理部分消息"), FAILED("回复未送出"), UNKNOWN("渠道受理结果未知");

        private final String label;
    }

    /** 投递异常发生的阶段，区别渲染、素材准备和实际创建消息。 */
    @Getter
    @RequiredArgsConstructor
    public enum ReplyStage {
        COMPOSE("整理回复"), RENDER("渲染回复"), ROUTE("选择发送渠道"), PREPARE("准备渠道素材"), SEND("发送消息");

        private final String label;
    }

    public enum Presentation {
        NATIVE, COMMAND_TEXT, TEXT_FALLBACK, OMITTED_DISABLED, OMITTED_INFEASIBLE;

        /**
         * 检查{@code uses}文本是否满足条件。
         *
         * @return 检查通过时返回 true
         */
        public boolean usesText() {
            return this == COMMAND_TEXT || this == TEXT_FALLBACK;
        }
    }
}
