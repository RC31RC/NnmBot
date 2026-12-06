package com.nnm.bot.qqsdk.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

/** 当前机器人和单聊用户的资料协议。 */
public final class QqOfficialUserDTO {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private QqOfficialUserDTO() {}

    /** 机器人自身的频道身份。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record CurrentUserDTO(String id, String username, String avatar, Boolean bot, String unionOpenid,
        String unionUserAccount) {
    }

    /** 单聊用户资料和主动发送授权。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record InfoDTO(String unionOpenid, String username, String avatar, Boolean allowProactiveMsg) {
    }
}
