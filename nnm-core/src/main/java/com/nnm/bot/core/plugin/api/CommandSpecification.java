package com.nnm.bot.core.plugin.api;

import com.nnm.bot.core.plugin.constant.CommandTemplateScene;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene.Common;
import java.util.List;

/** 模块强类型命令目录的单项定义，不包含运行时数据库配置。 */
public interface CommandSpecification {
    /** 返回稳定命令编码。 */
    String code();

    /** 返回默认中文显示名称。 */
    String displayName();

    /** 返回展示及前缀匹配优先级，数值越小越优先。 */
    int order();

    /** 免费后台维护命令的强制权限。普通命令默认没有此额外门槛。 */
    default String maintenancePermission() {
        return "";
    }

    /** @return 命令在帮助菜单中的业务分组名称 */
    default String helpSection() {
        return "机器人功能";
    }

    /** @return 按管理端展示顺序排列的可配置模板场景 */
    default List<CommandTemplateScene> templateScenes() {
        return List.of(Common.PRIMARY);
    }
}
