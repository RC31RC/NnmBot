package com.nnm.bot.warframe.runtime.pojo.vo.market;

import static com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.SET_SUFFIX;

import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.collection.CollUtil;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketOrderEntryDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketOrderPageDTO;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.nnm.bot.core.plugin.annotation.CommandTextHidden;
import com.nnm.bot.core.plugin.annotation.CommandTextInline;
import com.nnm.bot.warframe.runtime.mapper.WarframeTimeDisplay;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * WM 命令的精简展示对象，只展示当前商品的兑换值和当前页订单。
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record WarframeMarketOrderVO(@JsonPropertyDescription("物品") String itemName,
    @JsonPropertyDescription("图标") String iconUrl, @JsonPropertyDescription("平台") String platform,
    @JsonPropertyDescription("条件") String filter, @JsonPropertyDescription("分页") String pagination,
    @JsonPropertyDescription("最低售价") String lowestSellPrice, @JsonPropertyDescription("最高收购价") String highestBuyPrice,
    @JsonPropertyDescription("订单") List<OrderVO> orders, @JsonPropertyDescription("提示") String notice,
    @CommandTextHidden
    String platinumIcon,
    @JsonPropertyDescription("杜卡德金币")
    Integer ducats,
    @CommandTextHidden
    String ducatsIcon,
    @CommandTextHidden
    String ducatsLabel,
    @CommandTextHidden
    String reputationIcon,
    @CommandTextHidden
    String itemDescription,
    @CommandTextHidden
    String headerImageUrl) {

    /**
     * 命令边界选择展示字段，不改变 Service 的过滤、排序和分页结果。
     *
     * @param warframeMarketOrderPage 当前正在组装的业务结果。
     * @param platinumIcon 已采纳的白金图标，可为空。
     * @param ducatsIcon 已采纳的杜卡德金币图标，可为空。
     * @param reputationIcon 已入库的市场信誉图标，可为空。
     * @param headerImageUrl 已审核的市场命令图标，可为空。
     * @return 市场买卖订单与价格汇总的展示结果。
     */
    public static WarframeMarketOrderVO from(WarframeMarketOrderPageDTO warframeMarketOrderPage, String platinumIcon,
        String ducatsIcon, String reputationIcon, String headerImageUrl) {
        String direction = switch (warframeMarketOrderPage.filter()) {
            case BUY -> "买家";
            case SELL -> "卖家";
            case ALL -> "买家及卖家";
        };
        String filter = direction + (warframeMarketOrderPage.maxRankRequested() ? "，满级" : "");
        String icon = warframeMarketOrderPage.item() == null ? null : warframeMarketOrderPage.item().icon();
        String description = warframeMarketOrderPage.item() == null ? null : warframeMarketOrderPage.item().description();
        Integer ducats = warframeMarketOrderPage.exchangeDucats();
        String label = null;
        if (ducats != null)
            label = CharSequenceUtil.endWith(warframeMarketOrderPage.marketSlug(), SET_SUFFIX) ? "整套杜卡德" : "杜卡德金币";
        return new WarframeMarketOrderVO(warframeMarketOrderPage.itemName(), icon, warframeMarketOrderPage.platform(),
            filter,
            warframeMarketOrderPage.page() + "/" + Math.max(1, warframeMarketOrderPage.totalPages()) + " 页，共 "
                + warframeMarketOrderPage.totalOrders() + " 单",
            warframeMarketOrderPage.lowestSellPrice(), warframeMarketOrderPage.highestBuyPrice(),
            warframeMarketOrderPage.orders().stream().map(OrderVO::from).toList(),
            CollUtil.isEmpty(warframeMarketOrderPage.orders())
                ? (warframeMarketOrderPage.totalOrders() == 0 ? "没有符合条件的在线订单" : "此页没有订单，请查询前面的页码") : null,
            platinumIcon, ducats, ducatsIcon, label, reputationIcon, description, headerImageUrl);
    }

    /** 一单一行，只保留交易决策字段；不存在的等级、星星等不产生空占位。 */
    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record OrderVO(@JsonPropertyDescription("方向") String direction,
        @JsonPropertyDescription("玩家") String userName, @JsonPropertyDescription("单价") String price,
        @JsonPropertyDescription("数量") int quantity, @JsonPropertyDescription("状态") String status,
        @JsonPropertyDescription("规格") String specifications, @JsonPropertyDescription("市场信誉") String reputation,
        @JsonPropertyDescription("订单更新") String updatedAt) {

        /**
         * 将输入对象转换为当前业务数据对象。
         *
         * @param order 成员在输入集合中的位置。
         * @return 单个市场订单的展示内容。
         */
        private static OrderVO from(WarframeMarketOrderEntryDTO order) {
            List<String> specs = new ArrayList<>();
            if (order.rank() != null)
                specs.add("等级 " + order.rank());
            if (CharSequenceUtil.isNotBlank(order.subtype()))
                specs.add(order.subtype());
            if (order.charges() != null)
                specs.add("剩余 " + order.charges() + " 次");
            if (order.amberStars() != null)
                specs.add("琥珀星 " + order.amberStars());
            if (order.cyanStars() != null)
                specs.add("青蓝星 " + order.cyanStars());
            if (order.perTrade() != null && order.perTrade() > 1) {
                specs.add("每次交易 " + order.perTrade() + " 个");
            }
            return new OrderVO("buy".equals(order.orderType()) ? "收购" : "出售", order.userName(),
                order.platinum() + " 白金", order.quantity(), order.statusText(), String.join("，", specs),
                order.reputation(), updatedAt(order.updatedAt()));
        }

        /** 上游更新时间为可选的 ISO 时间，缺失或格式不符时仍展示已取得的订单。 */
        private static String updatedAt(String timestamp) {
            if (CharSequenceUtil.isBlank(timestamp))
                return null;
            try {
                return WarframeTimeDisplay.format(Instant.parse(timestamp));
            } catch (DateTimeParseException invalidTimestamp) {
                return null;
            }
        }
    }
}
