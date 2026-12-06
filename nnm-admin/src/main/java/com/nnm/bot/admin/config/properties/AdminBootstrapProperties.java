package com.nnm.bot.admin.config.properties;

import cn.hutool.core.text.CharSequenceUtil;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** 控制开发环境首次启动时的管理员账号初始化。 */
@ConfigurationProperties(prefix = "nnm.admin.bootstrap")
public class AdminBootstrapProperties {

    private boolean enabled;
    private String username = "admin";
    private String password = "";

    /**
     * 判断启用是否成立。
     *
     * @return 启用是否成立
     */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * 更新启用。
     *
     * @param enabled 启用
     */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /**
     * 读取用户名。
     *
     * @return 用户名文本
     */
    public String getUsername() {
        return username;
    }

    /**
     * 更新用户名。
     *
     * @param username 用户名
     */
    public void setUsername(String username) {
        this.username = username;
    }

    /**
     * 读取密码。
     *
     * @return 密码文本
     */
    public String getPassword() {
        return password;
    }

    /**
     * 更新密码。
     *
     * @param password 密码
     */
    public void setPassword(String password) {
        this.password = password;
    }

    /** 校验{@code When}启用。 */
    public void validateWhenEnabled() {
        if (!enabled) {
            return;
        }
        if (CharSequenceUtil.isBlank(username)) {
            throw new IllegalStateException("nnm.admin.bootstrap.username must be configured");
        }
        if (CharSequenceUtil.isBlank(password)) {
            throw new IllegalStateException("nnm.admin.bootstrap.password must be configured");
        }
    }
}
