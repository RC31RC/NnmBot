package com.nnm.bot.core.plugin.api;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.core.messaging.model.BotMarkdownMessage;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene.Common;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** 命令回复在平台编译前使用的不可变逻辑内容块。 */
public sealed interface ReplyBlock {
    /** 普通文本内容。 */
    record Text(String content) implements ReplyBlock {
        public Text {
            Objects.requireNonNull(content, "content");
            if (CharSequenceUtil.isBlank(content))
                throw new IllegalArgumentException("Empty text block");
        }
    }

    /** 插件选定的图片场景及展示数据；同一数据可直接格式化为文字。 */
    record HtmlData<T>(CommandTemplateScene scene, T data) implements ReplyBlock {
        @SuppressWarnings("unchecked")
        public HtmlData {
            Objects.requireNonNull(scene, "scene");
            data = (T)snapshot(Objects.requireNonNull(data, "data"));
        }

        public HtmlData(T data) {
            this(Common.PRIMARY, data);
        }
    }

    /** 图片附件资源。 */
    record Image(CommandAttachment resource) implements ReplyBlock {
        public Image {
            Objects.requireNonNull(resource, "resource");
            if (!resource.contentType().startsWith("image/")) {
                throw new IllegalArgumentException("Image resource must have an image MIME type");
            }
        }
    }

    /** 平台无关 Markdown 及必要的纯文本降级内容。 */
    record Markdown(BotMarkdownMessage message, String plainText) implements ReplyBlock {
        public Markdown {
            Objects.requireNonNull(message, "message");
            if (plainText != null && CharSequenceUtil.isBlank(plainText)) {
                throw new IllegalArgumentException("Declared Markdown fallback must be nonempty");
            }
            if (message.customTemplateId() != null && plainText == null) {
                throw new IllegalArgumentException("Custom Markdown templates require a plain-text fallback");
            }
        }

        public String plainTextContent() {
            if (plainText != null)
                return plainText;
            return message.plainTextContent();
        }
    }

    /** 可下载文件附件资源。 */
    record File(CommandAttachment resource) implements ReplyBlock {
        public File {
            Objects.requireNonNull(resource, "resource");
        }
    }

    private static Object snapshot(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> copy = new LinkedHashMap<>();
            map.forEach((key, item) -> {
                if (!(key instanceof String name))
                    throw new IllegalArgumentException("Data keys must be strings");
                copy.put(name, snapshot(item));
            });
            return Collections.unmodifiableMap(copy);
        }
        if (value instanceof Collection<?> collection)
            return collection.stream().map(ReplyBlock::snapshot).toList();
        if (value != null && value.getClass().isArray()) {
            throw new IllegalArgumentException("Use immutable lists instead of arrays in HTML data");
        }
        return value;
    }
}
