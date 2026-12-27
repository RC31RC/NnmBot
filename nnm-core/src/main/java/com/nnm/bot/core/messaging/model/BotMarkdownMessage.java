package com.nnm.bot.core.messaging.model;

import cn.hutool.core.text.CharSequenceUtil;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjUtil;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Markdown 只承载正文或模板参数，链接和命令由独立操作块统一编排。
 *
 * <p>
 * QQ 官方机器人既支持直接 Markdown 内容，也支持自定义模板 ID 和参数，因此模型同时保留这两种表达方式。
 * </p>
 *
 * @param content 直接发送的 Markdown 内容
 * @param customTemplateId QQ 官方 Markdown 模板 ID
 * @param params 模板参数
 */
public record BotMarkdownMessage(String content, String customTemplateId, Map<String, List<String>> params) {

    /**
     * 初始化机器人Markdown消息持有的状态与依赖。
     *
     * @param content 内容
     * @param customTemplateId {@code custom}模板标识
     * @param params 参数
     */
    public BotMarkdownMessage {
        content = CharSequenceUtil.isBlank(content) ? null : content;
        customTemplateId = CharSequenceUtil.isBlank(customTemplateId) ? null : CharSequenceUtil.trim(customTemplateId);
        params = immutableParams(params);
        if (ObjUtil.isNull(content) && ObjUtil.isNull(customTemplateId)) {
            throw new IllegalArgumentException("content or customTemplateId must not be blank");
        }
        if (ObjUtil.isNotNull(content) && ObjUtil.isNotNull(customTemplateId)) {
            throw new IllegalArgumentException("content and customTemplateId cannot both be configured");
        }
        if (ObjUtil.isNull(customTemplateId) && !params.isEmpty()) {
            throw new IllegalArgumentException("params require customTemplateId");
        }
    }

    /**
     * 用指定可消费的正文构造回复内容。
     *
     * @param content 内容
     * @return 可消费的正文
     */
    public static BotMarkdownMessage content(String content) {
        return new BotMarkdownMessage(content, null, Map.of());
    }

    /**
     * 返回模板。
     *
     * @param customTemplateId {@code custom}模板标识
     * @return 机器人Markdown消息
     */
    public static BotMarkdownMessage template(String customTemplateId) {
        return new BotMarkdownMessage(null, customTemplateId, Map.of());
    }

    /**
     * 返回模板。
     *
     * @param customTemplateId {@code custom}模板标识
     * @param params 参数
     * @return 机器人Markdown消息
     */
    public static BotMarkdownMessage template(String customTemplateId, Map<String, List<String>> params) {
        return new BotMarkdownMessage(null, customTemplateId, params);
    }

    /**
     * 返回纯文本文本内容。
     *
     * @return 纯文本文本内容文本
     */
    public String plainTextContent() {
        if (content == null)
            return "";
        return content.replaceAll("(?m)^[ \t]{0,3}`{3}[\\w+.-]*[ \t]*\\R", "")
            .replaceAll("(?m)^[ \t]{0,3}`{3}[ \t]*$", "").replaceAll("(?m)^\\s{0,3}#{1,6}\\s*", "")
            .replaceAll("(?m)^\\s*>\\s?", "").replaceAll("(?m)^\\s*[-+*]\\s+", "")
            .replaceAll("(?m)^\\s*\\d+[.)]\\s+", "").replaceAll("!?\\[([^]]*)]\\(([^)]*)\\)", "$1：$2")
            .replaceAll("!?\\[([^]]*)]\\[([^]]*)]", "$1 [$2]").replaceAll("`{1,3}", "")
            .replaceAll("(?<!\\w)(\\*\\*|__|~~|\\*|_)(?=\\S)", "").replaceAll("(?<=\\S)(\\*\\*|__|~~|\\*|_)(?!\\w)", "")
            .replaceAll("(?i)<(https?://[^>\\s]+)>", "$1").replaceAll("<[^>]+>", "").strip();
    }

    /**
     * 返回不可变参数。
     *
     * @param source 来源
     * @return 按键组织的列表映射
     */
    private static Map<String, List<String>> immutableParams(Map<String, List<String>> source) {
        if (MapUtil.isEmpty(source)) {
            return Map.of();
        }
        Map<String, List<String>> copy = new LinkedHashMap<>();
        source.forEach((key, values) -> {
            String normalizedKey = requireText(key, "parameter key");
            if (CollUtil.isEmpty(values)) {
                throw new IllegalArgumentException("parameter values must not be empty: " + normalizedKey);
            }
            List<String> normalizedValues = values.stream()
                .map(value -> Objects.requireNonNull(value, "parameter value must not be null")).toList();
            copy.put(normalizedKey, normalizedValues);
        });
        return Collections.unmodifiableMap(copy);
    }

    /**
     * 校验必需的文本。
     *
     * @param value 接受本次校验或规范化的值
     * @param field 字段
     * @return 必需文本文本
     */
    private static String requireText(String value, String field) {
        String normalized = CharSequenceUtil.trim(Objects.requireNonNull(value, field + " must not be null"));
        if (CharSequenceUtil.isEmpty(normalized)) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return normalized;
    }

}
