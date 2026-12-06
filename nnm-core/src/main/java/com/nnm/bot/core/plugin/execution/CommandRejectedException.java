package com.nnm.bot.core.plugin.execution;

import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.constant.CommonErrorCode;

/** 正常业务拒绝也必须回滚；回复载荷在事务结束后由命令入口处理。 */
public final class CommandRejectedException extends BusinessException {

    private final CommandResult result;

    /**
     * 构造命令已拒绝异常，保留错误定位所需的信息。
     *
     * @param result 当前操作使用的命令结果
     */
    public CommandRejectedException(CommandResult result) {
        super(CommonErrorCode.UNPROCESSABLE_ENTITY, "命令未完成");
        this.result = result;
    }

    /**
     * 返回结果。
     *
     * @return 包含业务状态和待回复内容的命令结果
     */
    public CommandResult result() {
        return result;
    }
}
