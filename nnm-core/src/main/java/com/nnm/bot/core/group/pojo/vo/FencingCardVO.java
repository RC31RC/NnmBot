package com.nnm.bot.core.group.pojo.vo;

import java.util.List;

/** 击剑只读卡片。模板只接收展示字段，不接触成员标识和可变库存。 */
public sealed interface FencingCardVO {
    /** 规则与命令示例。 */
    record GuideVO(List<RuleVO> commands, List<RuleVO> events, String terms) implements FencingCardVO {
    }

    /** 命令或战斗事件的单条说明。 */
    record RuleVO(String label, String detail) {
    }

    /** 商店显示当前余额，背包按批次显示持有数量。 */
    record ItemsVO(String summary, List<ItemVO> items, String hint) implements FencingCardVO {
    }

    /** 标价和库存均带单位，文字回退与图片一致。 */
    record ItemVO(long itemId, String icon, String name, String detail, String amount) {
    }

    /** 同一次查询得到的本群正负榜。 */
    record RankingVO(List<RankVO> positive, List<RankVO> negative, String hint) implements FencingCardVO {
    }

    /** 普通文本显示群名片或昵称，长度保留正负号。 */
    record RankVO(String name, String length, boolean self) {
    }
}
