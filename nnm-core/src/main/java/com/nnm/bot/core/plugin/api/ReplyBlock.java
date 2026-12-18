package com.nnm.bot.core.plugin.api;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.messaging.model.BotMarkdownMessage;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene.Common;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** 命令回复在平台编译前使用的不可变逻辑内容块。 */
public sealed interface ReplyBlock {
    /** 校验命令声明的原生键盘列数。 */
    private static void checkColumns(int columns) {
        if (columns < 1 || columns > 5)
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Invalid keyboard columns");
    }

    /** 普通文本内容。 */
    record Text(String content, boolean copyable) implements ReplyBlock {
        /** 普通正文可以与图片、按钮一起呈现。 */
        public Text(String content) {
            this(content, false);
        }

        /**
         * 初始化文本持有的状态与依赖。
         *
         * @param content 内容
         * @param copyable 文本需要逐字复制时保留其字面含义
         */
        public Text {
            Objects.requireNonNull(content, "content");
            if (CharSequenceUtil.isBlank(content))
                throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Empty text block");
        }
    }

    /** 命令编排中独立的分页和关联导航，具体呈现由回复层选择。 */
    record Navigation(int columns, List<RelatedCommand> commands) implements ReplyBlock {
        /**
         * 初始化导航持有的状态与依赖。
         *
         * @param commands 命令
         */
        public Navigation {
            checkColumns(columns);
            commands = List.copyOf(commands);
        }
    }

    /** 已鉴权的关联操作，编排时随正文生成按钮或可用的文字命令。 */
    record Actions(int columns, List<ReplyAction> items) implements ReplyBlock {
        /**
         * 保存通过配置和权限检查的操作。
         *
         * @param items 按展示顺序排列的操作
         */
        public Actions {
            checkColumns(columns);
            items = List.copyOf(items);
        }
    }

    /** 插件选定的图片场景、展示数据及可选的专用文字降级。 */
    record HtmlData<T>(CommandTemplateScene scene, T data, String plainText) implements ReplyBlock {
        private static final String USAGE_TEXT = "使用说明";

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
         */
        @SuppressWarnings("unchecked")
        public HtmlData {
            Objects.requireNonNull(scene, "scene");
            data = (T)snapshot(Objects.requireNonNull(data, "data"));
        }

        /**
         * 初始化HTML 模板数据持有的状态与依赖。
         *
         * @param scene 场景
         * @param data 数据
         */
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
