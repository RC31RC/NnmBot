package com.nnm.bot.admin.config;

import cn.dev33.satoken.fun.SaParamFunction;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import com.nnm.bot.admin.config.properties.AdminBootstrapProperties;
import com.nnm.bot.admin.config.properties.AdminSessionProperties;
import com.nnm.bot.admin.config.properties.WebCorsProperties;
import com.nnm.bot.admin.service.auth.RbacAccountService;
import jakarta.annotation.Resource;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** 配置管理端 Sa-Token 会话与 Web MVC 鉴权集成。 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({AdminBootstrapProperties.class, WebCorsProperties.class, AdminSessionProperties.class})
public class SaTokenConfig implements WebMvcConfigurer {

    @Resource
    private RbacAccountService rbacAccountService;

    @Resource
    private WebCorsProperties webCorsProperties;

    /**
     * 添加{@code Interceptors}。
     *
     * @param interceptorRegistry 注册表
     */
    @Override
    public void addInterceptors(InterceptorRegistry interceptorRegistry) {
        interceptorRegistry.addInterceptor(new AdminSaInterceptor(handler -> {
            StpUtil.checkLogin();
            rbacAccountService.checkEnabled(StpUtil.getLoginIdAsLong());
        })).addPathPatterns("/api/admin/**").excludePathPatterns("/api/admin/auth/login", "/api/admin/auth/refresh",
            "/api/admin/auth/logout");
    }

    /**
     * 添加CORS映射集合。
     *
     * @param corsRegistry 注册表
     */
    @Override
    public void addCorsMappings(CorsRegistry corsRegistry) {
        // 刷新 Cookie 只允许明确配置的管理端来源携带，不继承宽泛的开发网段匹配。
        corsRegistry.addMapping("/api/admin/auth/**")
            .allowedOrigins(webCorsProperties.getAllowedOrigins().toArray(String[]::new))
            .allowedMethods("POST", "OPTIONS").allowedHeaders("Content-Type", "X-Nnm-Session").allowCredentials(true)
            .maxAge(webCorsProperties.getMaxAge());
        corsRegistry.addMapping("/**").allowedOrigins(webCorsProperties.getAllowedOrigins().toArray(String[]::new))
            .allowedOriginPatterns(webCorsProperties.getAllowedOriginPatterns().toArray(String[]::new))
            .allowedMethods(webCorsProperties.getAllowedMethods().toArray(String[]::new))
            .allowedHeaders(webCorsProperties.getAllowedHeaders().toArray(String[]::new))
            .allowCredentials(webCorsProperties.isAllowCredentials()).maxAge(webCorsProperties.getMaxAge());
    }

    /**
     * 返回密码编码器。
     *
     * @return 密码编码器
     */
    @Bean
    static PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * SSE 完成时 Servlet 会发起 ASYNC 二次分派，此时 Sa-Token 的请求上下文已结束， 不能再次执行依赖 ThreadLocal 上下文的认证和注解鉴权。
     */
    static final class AdminSaInterceptor extends SaInterceptor {

        /**
         * 初始化后台{@code Sa}拦截器持有的状态与依赖。
         *
         * @param auth 认证
         */
        AdminSaInterceptor(SaParamFunction<Object> auth) {
            super(auth);
        }

        /**
         * 检查{@code preHandle}是否满足条件。
         *
         * @param servletRequest 当前请求的 HTTP 上下文
         * @param servletResponse 供写入状态、标头或响应体的 HTTP 响应
         * @param handler 由当前流程调用的业务回调
         * @return 检查通过时返回 true
         * @throws Exception 底层操作失败且无法在本层恢复
         */
        @Override
        public boolean preHandle(HttpServletRequest servletRequest, HttpServletResponse servletResponse, Object handler)
            throws Exception {
            if (servletRequest.getDispatcherType() == DispatcherType.ASYNC
                || "OPTIONS".equalsIgnoreCase(servletRequest.getMethod())) {
                return true;
            }
            return super.preHandle(servletRequest, servletResponse, handler);
        }
    }
}
