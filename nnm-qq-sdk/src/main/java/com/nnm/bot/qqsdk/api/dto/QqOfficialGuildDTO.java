package com.nnm.bot.qqsdk.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.util.List;

/** 频道及子频道协议模型。 */
public final class QqOfficialGuildDTO {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private QqOfficialGuildDTO() {}

    /** 频道及当前用户在其中的身份。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record GuildDTO(String id, String name, String icon, String ownerId, Boolean owner, Integer memberCount,
        Integer maxMembers, String description, String joinedAt) {
    }

    /** 当前机器人所属频道的列表。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record GuildsDTO(List<GuildDTO> guilds) {
    }

    /** 子频道资料与权限。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record ChannelDTO(String id, String guildId, String name, Integer type, Integer subType, Integer position,
        String parentId, String ownerId, Integer privateType, Integer speakPermission, String applicationId,
        String permissions) {
    }

    /** 频道下的子频道列表。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record ChannelsDTO(List<ChannelDTO> channels) {
    }

    /** 创建子频道的参数。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record ChannelCreateDTO(String name, Integer type, Integer subType, Integer position, String parentId,
        Integer privateType, List<String> privateUserIds, Integer speakPermission, String applicationId) {
    }

    /** 待调整的子频道字段。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record ChannelUpdateDTO(String name, Integer position, String parentId, Integer privateType,
        Integer speakPermission) {
    }
}
