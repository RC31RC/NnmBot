package com.nnm.bot.qqsdk.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonProperty;

/** 菜单、面板、互动回调及 URL Link 协议模型。 */
public final class QqOfficialInteractionDTO {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private QqOfficialInteractionDTO() {}

    /** 应用菜单及其保存版本。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record MenuDTO(Integer version, MenuContentDTO menu) {
    }

    /** 应用菜单项集合。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record MenuContentDTO(List<MenuItemDTO> items) {
    }

    /** 菜单及可选的子菜单。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record MenuItemDTO(String name, String type, List<MenuItemDTO> subMenuItems, String sendMessage, String link,
        @JsonProperty("switch") MenuSwitchDTO switchSetting) {
    }

    /** 菜单开关的标识与初始值。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record MenuSwitchDTO(String switchId, @JsonProperty("default") Boolean defaultValue) {
    }

    /** 当前作用域内的面板页。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record PanelsDTO(List<PanelDTO> records, String nextCursor, Boolean isEnd) {
    }

    /** 面板记录及其关联的用户和群。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record PanelDTO(String panelId, String scope, String targetType, PanelContentDTO panel, String createdAt,
        String updatedAt, Integer version, List<String> userOpenids, List<String> groupOpenids) {
    }

    /** 面板的内容和版本。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record PanelContentDTO(List<PanelItemDTO> items, String remark, Integer version) {
    }

    /** 面板内可访问的操作。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record PanelItemDTO(String name, String desc, String type, Boolean onlyAdmin, String link) {
    }

    /** 添加或移除面板作用对象。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record PanelTargetDTO(String op, List<String> userOpenids, List<String> groupOpenids) {
    }

    /** 互动事件的响应码。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record InteractionAckDTO(Integer code) {
    }

    /** URL Link 的回调参数。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record UrlLinkDTO(String callbackData) {
    }

    /** 平台签发的 URL Link。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record UrlLinkResultDTO(LinkDTO data) {
    }

    /** 可用于打开 QQ 会话的链接。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record LinkDTO(String url) {
    }
}
