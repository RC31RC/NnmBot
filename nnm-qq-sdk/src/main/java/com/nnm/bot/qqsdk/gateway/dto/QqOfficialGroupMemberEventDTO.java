package com.nnm.bot.qqsdk.gateway.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** GROUP_MEMBER_ADD 和 GROUP_MEMBER_REMOVE 使用的 QQ 群内身份及事件时间。 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record QqOfficialGroupMemberEventDTO(Long timestamp, @JsonProperty("group_openid") String groupOpenid,
    @JsonProperty("member_openid") String memberOpenid, @JsonProperty("user_openid") String userOpenid,
    @JsonProperty("union_group_openid") String unionGroupOpenid) {
}
