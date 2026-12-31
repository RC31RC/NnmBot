package com.nnm.bot.core.plugin.constant;

import com.nnm.bot.common.error.ErrorCode;
import java.util.Locale;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/** 同一业务域的稳定枚举；持久化值与 API 枚举字符串保持不变。 */
public final class CommandExecutionConstants {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private CommandExecutionConstants() {}

    /** 调用来源由 Java 入口确定，与渠道身份和参数格式彼此独立。 */
    public enum CommandExecutionSource {
        BOT_MESSAGE, MCP
    }

    /** 只决定参数是否需要文本解析，不改变准入、事务与异常处理边界。 */
    public enum CommandInputMode {
        TEXT, STRUCTURED
    }

    @Getter
    @RequiredArgsConstructor
    public enum CommandIngressResult {
        NOT_MATCHED("无匹配触发词"), ACCEPTED("已接纳"), REJECTED_CAPACITY("命令队列容量不足"), REJECTED_SHUTDOWN("命令入口已经停止接纳"),
        REJECTED_TOO_LARGE("消息超过大小限制"), REJECTED_UNMANAGED_GROUP("来源群组未绑定启用的逻辑群组");

        private final String description;

        /**
         * 检查{@code handled}是否满足条件。
         *
         * @return 检查通过时返回 true
         */
        public boolean handled() {
            return this != NOT_MATCHED;
        }
    }

    /** 异常回复发出后，命令入口是否继续报告原失败；不影响事务回滚。 */
    public enum FailurePropagation {
        COMPLETE, RETHROW
    }

    /** 业务处理结果决定是否结算，与渠道能否送达分开判断。 */
    public enum CommandResultStatus {
        /** 业务处理完成，可以提交扣费和奖励。 */
        SUCCESS,

        /** 仅展示选项或已有状态。保留交互内容，不提交写入、扣费或奖励。 */
        INTERACTION,

        /** 参数校验或业务条件不满足，响应可发送，但不能视为成功执行。 */
        REJECTED
    }

    public enum IngressState {
        QUEUED, DISPATCHING, RUNNING, TERMINATED
    }

    /** 命令入口指标的稳定事件，不以任意业务文本作为指标标签。 */
    public enum IngressEvent {
        RECEIVED, UNMATCHED, ACCEPTED, SUBMISSION_REJECTED, CONNECTION_INVALID, COMPLETED, FAILED, TERMINATED, EXPIRED,
        CANCELLED, MATCH_FAILED, REJECTED_CAPACITY, REJECTED_SHUTDOWN, REJECTED_TOO_LARGE, REJECTED_UNMANAGED_GROUP;

        /** 保留监控面板使用的小写标签。 */
        public String tag() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** 入口等待与执行耗时分别统计。 */
    public enum IngressPhase {
        WAIT, EXECUTION;

        /** 保留监控面板使用的小写标签。 */
        public String tag() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** 命令匹配、结算和投递的状态错误；内部诊断不作为用户输入错误回显。 */
    @Getter
    @RequiredArgsConstructor
    public enum CommandErrorCode implements ErrorCode {
        TOOL_COOLDOWN(42951, "命令仍在冷却时间内，请稍后再试", HttpStatus.TOO_MANY_REQUESTS),
        TOOL_DUPLICATE(40951, "本次请求已处理，请勿重复操作", HttpStatus.CONFLICT),
        TOOL_CHANGED(40952, "命令配置已变更，请重新查询", HttpStatus.CONFLICT), TOOL_DISABLED(40953, "该命令已停用", HttpStatus.CONFLICT),
        TOOL_GROUP_DISABLED(40351, "当前群绑定已变更或停用", HttpStatus.FORBIDDEN),
        TOOL_ACCESS_DENIED(40352, "当前成员没有执行该命令的权限", HttpStatus.FORBIDDEN),
        MAINTENANCE_PERMISSION_REQUIRED(40353, "请绑定具有维护权限的后台账号", HttpStatus.FORBIDDEN),
        MAINTENANCE_POINTS_INVALID(40954, "后台维护命令必须关闭积分收支", HttpStatus.CONFLICT),
        COMMAND_DISABLED(40930, "命令已禁用，无法发送回复", HttpStatus.CONFLICT),
        SOURCE_GROUP_UNAVAILABLE(40938, "来源群组绑定已变更或停用，无法发送回复", HttpStatus.CONFLICT),
        MATCH_RESULT_INVALID(50030, "命令匹配状态无效", HttpStatus.INTERNAL_SERVER_ERROR),
        INGRESS_STATE_INVALID(50031, "命令入口状态异常", HttpStatus.INTERNAL_SERVER_ERROR),
        SETTLEMENT_INCONSISTENT(50032, "命令积分结算状态异常", HttpStatus.INTERNAL_SERVER_ERROR),
        DELIVERY_PLAN_INVALID(50033, "命令回复计划无效", HttpStatus.INTERNAL_SERVER_ERROR),
        ADVICE_CONFIGURATION_INVALID(50034, "命令异常处理配置无效", HttpStatus.INTERNAL_SERVER_ERROR),
        COMMAND_CONFIGURATION_INVALID(50035, "命令目录配置无效", HttpStatus.INTERNAL_SERVER_ERROR),
        COMMAND_INPUT_INVALID(50036, "命令输入状态无效", HttpStatus.INTERNAL_SERVER_ERROR),
        RECEIPT_CAPACITY_EXCEEDED(50341, "命令回执过多，请稍后重试", HttpStatus.SERVICE_UNAVAILABLE),
        REPLY_CAPABILITY_CHANGED(50342, "当前会话回复能力已变化，请稍后重试", HttpStatus.SERVICE_UNAVAILABLE),
        INGRESS_INTERRUPTED(50340, "命令派发已中断，请稍后重试", HttpStatus.SERVICE_UNAVAILABLE);

        private final int code;
        private final String message;
        private final HttpStatus status;
    }

}
