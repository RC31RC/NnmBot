package com.nnm.bot.qqsdk.gateway;

import com.nnm.bot.qqsdk.gateway.dto.QqOfficialGatewayFrameDTO;
import java.util.function.BooleanSupplier;

/** 接收 Gateway 状态与分发事件。事件回调运行于 SDK 入站执行器。 */
@FunctionalInterface
public interface QqOfficialGatewayListener {
    /**
     * 接收一次平台事件。异步处理开始前可检查原连接是否仍有效。
     *
     * @param frame QQ 事件帧，包含被动回复所需的外层事件 ID 及可绑定为 DTO 的载荷
     * @param receivedAt 当前 JVM 接收时间，单位为毫秒
     * @param connectionValid 原会话与租约检查
     * @throws Exception 调用方无法解析或接纳该事件时
     */
    void onDispatch(QqOfficialGatewayFrameDTO frame, long receivedAt, BooleanSupplier connectionValid) throws Exception;

    /**
     * 入站执行器满载时报告当前事件未被接纳，会话继续运行。
     *
     * @param eventType 被拒绝的事件类型
     * @param failure 执行器拒绝的原因
     */
    default void onDispatchRejected(String eventType, Throwable failure) {}

    /** 通知接入方当前分片已经开始建连。 */
    default void onConnecting() {}

    /** 通知接入方当前分片已收到 READY 或 RESUMED。 */
    default void onReady() {}

    /** 通知接入方当前分片已断开，可以撤销可用状态。 */
    default void onDisconnected() {}

    /**
     * 报告连接协议失败，调用方可据此更新实例状态。
     *
     * @param failure SDK 检测到的协议或传输异常
     */
    default void onFailure(Throwable failure) {}
}
