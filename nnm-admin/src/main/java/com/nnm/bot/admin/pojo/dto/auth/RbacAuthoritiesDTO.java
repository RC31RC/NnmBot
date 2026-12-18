package com.nnm.bot.admin.pojo.dto.auth;

import java.util.List;

/** 从已启用角色提取的角色码与可用权限码。 */
public record RbacAuthoritiesDTO(List<String> roles, List<String> permissions) {
}
