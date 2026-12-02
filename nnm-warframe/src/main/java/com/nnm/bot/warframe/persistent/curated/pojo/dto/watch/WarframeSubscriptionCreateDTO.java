package com.nnm.bot.warframe.persistent.curated.pojo.dto.watch;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 后台成员订阅的主题和可选筛选输入。 */
public record WarframeSubscriptionCreateDTO(@NotBlank @Size(max = 32) String type, @Size(max = 500) String condition) {
}
