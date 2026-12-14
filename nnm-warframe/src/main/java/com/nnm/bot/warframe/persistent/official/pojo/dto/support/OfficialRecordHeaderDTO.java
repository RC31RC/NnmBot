package com.nnm.bot.warframe.persistent.official.pojo.dto.support;

import cn.hutool.core.text.CharSequenceUtil;

/** 从类型化输入提取的公共检索字段，不覆盖源字段原值。 */
public record OfficialRecordHeaderDTO(String officialName, String localizedName, String parentName,
    String productCategory, String description) {
    /** 预览与持久化使用同一套检索字段首尾空白规则。 */
    public OfficialRecordHeaderDTO {
        officialName = CharSequenceUtil.trimToNull(officialName);
        localizedName = CharSequenceUtil.trimToNull(localizedName);
        parentName = CharSequenceUtil.trimToNull(parentName);
        productCategory = CharSequenceUtil.trimToNull(productCategory);
        description = CharSequenceUtil.trimToNull(description);
    }
}
