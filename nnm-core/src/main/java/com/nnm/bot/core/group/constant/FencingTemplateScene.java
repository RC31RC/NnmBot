package com.nnm.bot.core.group.constant;

import com.nnm.bot.core.plugin.constant.CommandTemplateScene;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** 击剑专用卡片场景，规则说明使用公共 usage 场景。 */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum FencingTemplateScene implements CommandTemplateScene {
    SHOP("shop", "道具商店"), BAG("bag", "我的背包"), RANK("rank", "正负排行");

    private final String code;
    private final String label;
}
