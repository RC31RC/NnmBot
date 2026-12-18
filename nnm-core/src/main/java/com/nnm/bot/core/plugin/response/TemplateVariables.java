package com.nnm.bot.core.plugin.response;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;

/** 仲裁预热与实时命令共用同一套变量包装，避免重复转换或生成不同缓存键。 */
public final class TemplateVariables {
    private TemplateVariables() {}

    /** Jackson 的无类型对象映射统一产生字符串键，非对象根节点按模板合同放在 items 下。 */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> from(ObjectMapper objectMapper, Object source) {
        Object value = objectMapper.convertValue(source, Object.class);
        return value instanceof Map<?, ?> ? (Map<String, Object>)value : Map.of("items", value);
    }
}
