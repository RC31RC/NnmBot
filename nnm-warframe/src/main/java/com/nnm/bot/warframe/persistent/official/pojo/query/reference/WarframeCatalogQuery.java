package com.nnm.bot.warframe.persistent.official.pojo.query.reference;

import com.nnm.bot.warframe.constant.WarframeCatalogSection;

/** 群命令与工具共用的资料参数。页码从 1 开始，等级只用于 MOD 和赋能，第二名称只用于对比。 */
public record WarframeCatalogQuery(String keyword, int page, WarframeCatalogSection section, Integer rank,
    String other) {
}
