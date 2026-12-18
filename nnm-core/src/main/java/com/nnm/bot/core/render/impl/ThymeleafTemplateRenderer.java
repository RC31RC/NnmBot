package com.nnm.bot.core.render.impl;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.core.render.TemplateImageDecorator;
import com.nnm.bot.core.render.TemplateRenderer;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.StringTemplateResolver;

/** 使用受限的 Thymeleaf 内联模式处理 HTML 模板。 */
@Component
public class ThymeleafTemplateRenderer implements TemplateRenderer {

    /** 限制进入 Thymeleaf 解析器的模板长度。 */
    private static final int MAX_INLINE_TEMPLATE_LENGTH = 256 * 1024;
    /** 禁止模板通过类型表达式访问 Java 类型。 */
    private static final Pattern TYPE_EXPRESSION = Pattern.compile("(?i)(?<![a-z0-9_])t\\s*\\(");

    /** 应用启动时注册的 Thymeleaf 模板引擎。 */
    @Resource
    private SpringTemplateEngine springTemplateEngine;

    /** 可选的业务图片装饰器，核心模块独立运行时不依赖任何业务实现。 */
    @Autowired(required = false)
    private List<TemplateImageDecorator> templateImageDecorators = List.of();

    /** 配置只解析传入的字符串模板，不启用模板缓存。 */
    @PostConstruct
    void initialize() {
        this.springTemplateEngine.setTemplateResolver(inlineTemplateResolver());
    }

    /**
     * 渲染HTML。
     *
     * @param html HTML
     * @param variables {@code variables}
     * @return 渲染HTML文本
     */
    @Override
    public String renderHtml(String html, Map<String, Object> variables) {
        if (CharSequenceUtil.isBlank(html)) {
            throw new IllegalArgumentException("inline html must not be blank");
        }
        Map<String, Object> safeVariables = MapUtil.isEmpty(variables) ? Map.of() : variables;
        validateInlineTemplate(html);
        Context context = new Context();
        context.setVariables(safeVariables);
        String rendered = this.springTemplateEngine.process(html, context);
        for (TemplateImageDecorator decorator : templateImageDecorators)
            rendered = decorator.decorate(rendered);
        return rendered;
    }

    /**
     * 拒绝脚本、资源链接和不受支持的表达式，保持模板执行范围受限。
     *
     * @param html 待检查的模板
     * @throws IllegalArgumentException 模板超长或包含禁止表达式时
     */
    private static void validateInlineTemplate(String html) {
        if (html.length() > MAX_INLINE_TEMPLATE_LENGTH) {
            throw new IllegalArgumentException("inline html template is too large");
        }
        String lowerCase = html.toLowerCase(Locale.ROOT);
        if (lowerCase.contains("<script") || lowerCase.contains("th:utext") || lowerCase.contains("@{")
            || TYPE_EXPRESSION.matcher(html).find() || lowerCase.contains("__")) {
            throw new IllegalArgumentException("inline html contains unsupported expression");
        }
        // 由 Thymeleaf 解析 th:each/th:with 的局部作用域和缺失的可选值。
        // 不能仅按入参键检查表达式根，否则会拒绝合法的局部变量模板。
    }

    /** 创建不访问外部模板资源且不缓存模板的解析器。 */
    private static StringTemplateResolver inlineTemplateResolver() {
        StringTemplateResolver stringTemplateResolver = new StringTemplateResolver();
        stringTemplateResolver.setName("nnmbotInlineTemplateResolver");
        stringTemplateResolver.setTemplateMode(TemplateMode.HTML);
        stringTemplateResolver.setCacheable(false);
        return stringTemplateResolver;
    }
}
