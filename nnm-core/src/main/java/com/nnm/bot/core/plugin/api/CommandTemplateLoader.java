package com.nnm.bot.core.plugin.api;

import java.util.List;

/** 管理模块为每个节点提供完整的启用模板集合。 */
public interface CommandTemplateLoader {
    /** 一次读取全部启用场景，查询失败时向调用方传播异常。 */
    List<CommandTemplateEntryDTO> loadActiveTemplates();
}
