package com.nnm.bot.core.plugin.api;

import cn.hutool.core.text.CharSequenceUtil;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.messaging.constant.BotMessageConstants;
import com.nnm.bot.core.messaging.model.BotMarkdownMessage;
import com.nnm.bot.core.messaging.model.BotMemberMention;
import com.nnm.bot.core.messaging.model.RelatedCommand;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene.Common;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/** 命令回复在平台编译前使用的不可变逻辑内容块。 */
public sealed interface ReplyBlock {
    /** 校验命令声明的原生键盘列数。 */
    private static void checkColumns(int columns) {
        if (columns < 1 || columns > BotMessageConstants.MAX_KEYBOARD_COLUMNS)
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Invalid keyboard columns");
    }

    /** 普通文本内容。 */
    record Text(String content, boolean copyable, List<BotMemberMention> mentions) implements ReplyBlock {
        /** 普通正文可以与图片、按钮一起呈现。 */
        public Text(String content) {
            this(content, false, List.of());
        }

        /**
         * 初始化文本持有的状态与依赖。
         *
         * @param content 内容
         * @param mentions 正文中按位置排列的群成员提及
         * @param copyable 文本需要逐字复制时保留其字面含义
         */
        public Text {
            mentions = List.copyOf(mentions);
            Objects.requireNonNull(content, "content");
            if (CharSequenceUtil.isBlank(content))
                throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Empty text block");
        }
    }

    /** 命令编排中独立的分页和关联导航，具体呈现由回复层选择。 */
    record Navigation(int columns, List<RelatedCommand> commands) implements ReplyBlock {
        /**
         * 业务插件只给出分组建议，出站阶段根据标签宽度和渠道能力决定实际行数。
         *
         * @param columns 期望的最大列数
         * @param commands 按显示顺序排列的命令声明
         */
        public Navigation {
            checkColumns(columns);
            commands = List.copyOf(commands);
        }
    }

    /** 已组装的关联操作，触发后再以实际调用者身份执行命令校验。 */
    record Actions(int columns, List<ReplyAction> items) implements ReplyBlock {
        /**
         * 保存按命令声明生成的操作。
         *
         * @param items 按展示顺序排列的操作
         */
        public Actions {
            checkColumns(columns);
            items = List.copyOf(items);
        }
    }

    /**
     * data 是命令的业务结果。仅当模板和渲染器均可用时才调用 templateMapper， 映射不得再次执行命令、修改输入或依赖已经结束的业务事务。
     */
    record HtmlData<T>(CommandTemplateScene scene, T data, String plainText,
        @JsonIgnore Function<T, ?> templateMapper) implements ReplyBlock {
        private static final String USAGE_TEXT = "使用说明";

        /** 在图片渲染的异常边界内构造一次模板变量，失败时原始 data 仍可转成文字。 */
        public Object templateData() {
            return templateMapper == null ? data : templateMapper.apply(data);
        }

        /**
         * @param text 用法提示，也是模板不可用时的文字回复
         * @return 固定场景和模板字段的说明块
         */
        public static HtmlData<Map<String, String>> usage(String text) {
            return new HtmlData<>(Common.USAGE, Map.of(USAGE_TEXT, text), text);
        }

        /**
         * 初始化HTML 模板数据持有的状态与依赖。
         *
         * @param scene 场景
         * @param data 数据
         * @param plainText 纯文本文本
         * @param templateMapper 仅图片阶段需要的额外转换，直接使用业务字段时为空
         */
        @SuppressWarnings("unchecked")
        public HtmlData {
            Objects.requireNonNull(scene, "scene");
            data = (T)snapshot(Objects.requireNonNull(data, "data"));
        }

        /** 直接使用业务字段作为模板变量，保留插件指定的文字降级内容。 */
        public HtmlData(CommandTemplateScene scene, T data, String plainText) {
            this(scene, data, plainText, null);
        }

        /** 使用指定模板场景和自动文字降级。 */
        public HtmlData(CommandTemplateScene scene, T data) {
            this(scene, data, null);
        }

        /**
         * 初始化HTML 模板数据持有的状态与依赖。
         *
         * @param data 数据
         */
        public HtmlData(T data) {
            this(Common.PRIMARY, data, null);
        }
    }

    /** 可发送的单张图片附件。 */
    record Image(CommandAttachment resource) implements ReplyBlock {
        /**
         * 初始化图像持有的状态与依赖。
         *
         * @param resource 资源
         */
        public Image {
            Objects.requireNonNull(resource, "resource");
            if (!resource.contentType().startsWith("image/")) {
                throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID,
                    "Image resource must have an image MIME type");
            }
        }
    }

    /** 平台无关 Markdown 及必要的纯文本降级内容。 */
    record Markdown(BotMarkdownMessage message, String plainText) implements ReplyBlock {
        /**
         * 初始化Markdown持有的状态与依赖。
         *
         * @param message 消息
         * @param plainText 纯文本文本
         */
        public Markdown {
            Objects.requireNonNull(message, "message");
            if (plainText != null && CharSequenceUtil.isBlank(plainText)) {
                throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID,
                    "Declared Markdown fallback must be nonempty");
            }
            if (message.customTemplateId() != null && plainText == null) {
                throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID,
                    "Custom Markdown templates require a plain-text fallback");
            }
        }

        /**
         * 返回纯文本文本内容。
         *
         * @return 纯文本文本内容文本
         */
        public String plainTextContent() {
            if (plainText != null)
                return plainText;
            return message.plainTextContent();
        }
    }

    /** 可下载文件附件资源。 */
    record File(CommandAttachment resource) implements ReplyBlock {
        /**
         * 初始化文件持有的状态与依赖。
         *
         * @param resource 资源
         */
        public File {
            Objects.requireNonNull(resource, "resource");
        }
    }

    /**
     * 返回快照。
     *
     * @param value 本次操作接收的值
     * @return 对象
     */
    private static Object snapshot(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> copy = new LinkedHashMap<>();
            map.forEach((key, item) -> {
                if (!(key instanceof String name))
                    throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Data keys must be strings");
                copy.put(name, snapshot(item));
            });
            return Collections.unmodifiableMap(copy);
        }
        if (value instanceof Collection<?> collection)
            return collection.stream().map(ReplyBlock::snapshot).toList();
        if (value != null && value.getClass().isArray()) {
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID,
                "Use immutable lists instead of arrays in HTML data");
        }
        return value;
    }
}
