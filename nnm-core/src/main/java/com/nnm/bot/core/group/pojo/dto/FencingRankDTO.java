package com.nnm.bot.core.group.pojo.dto;

/** 排行只返回长度、用于本机名片查询及本人标记的身份键，不加载玩家背包。 */
public record FencingRankDTO(int lengthCm, long memberId, String qqId, String memberOpenid) {
}
