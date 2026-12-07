package com.nnm.bot.warframe.constant;

import com.nnm.bot.core.plugin.constant.CommandTemplateScene;

/** 订阅功能由后台发送的可管理模板场景。 */
public enum SubscriptionTemplateScene implements CommandTemplateScene {
    NOTIFICATION;

    /** @return 订阅事件实际触发时使用的场景编码。 */
    @Override
    public String code() {
        return "notification";
    }

    /** @return 管理端展示名称。 */
    @Override
    public String label() {
        return "订阅通知";
    }
}
