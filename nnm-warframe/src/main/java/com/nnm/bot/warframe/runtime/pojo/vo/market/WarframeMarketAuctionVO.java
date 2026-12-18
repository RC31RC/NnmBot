package com.nnm.bot.warframe.runtime.pojo.vo.market;

import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.collection.CollUtil;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionEntryDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionPageDTO;
import com.nnm.bot.common.response.PageResult;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.nnm.bot.core.plugin.annotation.CommandTextHidden;
import com.nnm.bot.core.plugin.annotation.CommandTextInline;
import com.nnm.bot.warframe.runtime.mapper.market.WarframeMarketItemMapper;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionEntryDTO.AuctionItemDTO;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;

/** 拍卖命令只展示报价、玩家和武器规格，不重复返回目录标识及完整接口对象。 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record WarframeMarketAuctionVO(@JsonPropertyDescription("武器") String weapon,
    @JsonPropertyDescription("武器图标") String iconUrl, @JsonPropertyDescription("分页") String pagination,
    @JsonPropertyDescription("拍卖") List<AuctionVO> auctions, @JsonPropertyDescription("提示") String notice,
    @CommandTextHidden String platinumIcon, @CommandTextHidden String headerImageUrl,
    @CommandTextHidden String reputationIcon, @CommandTextHidden String itemDescription) {

    /**
     * 组装拍卖报价、币种图标及已复核词条，未复核的订单保留挂牌原值。
     *
     * @param warframeMarketAuctionPage 当前正在组装的业务结果。
     * @param iconUrl 已确认武器的图标地址，可为空。
     * @param platinumIcon 已采纳的白金图标，可为空。
     * @param headerImageUrl 命令类别的已入库图标，可为空。
     * @param reputationIcon 已入库的市场信誉图标，可为空。
     * @param itemDescription 已匹配的官方武器简介，可为空。
     * @param attributeName 属性名称。
     * @param reviews 当前页已复核的词条。
     * @return 市场拍卖查询的分页展示结果。
     */
    public static WarframeMarketAuctionVO from(WarframeMarketAuctionPageDTO warframeMarketAuctionPage, String iconUrl,
        String platinumIcon, String headerImageUrl, String reputationIcon, String itemDescription,
        Function<String, String> attributeName, Map<String, AuctionReviewVO> reviews) {
        PageResult<WarframeMarketAuctionEntryDTO> page = warframeMarketAuctionPage.auctions();
        return new WarframeMarketAuctionVO(warframeMarketAuctionPage.weapon(), iconUrl,
            page.current() + "/" + Math.max(1, (int)Math.ceil((double)page.total() / Math.max(1, page.size())))
                + " 页，共 " + page.total() + " 单",
            page.records().stream()
                .map(auction -> AuctionVO.from(auction, attributeName,
                    auction.id() == null ? null : reviews.get(auction.id())))
                .toList(),
            CollUtil.isEmpty(page.records()) ? "当前页没有符合条件的拍卖" : null, platinumIcon, headerImageUrl, reputationIcon,
            WarframeMarketItemMapper.cardDescription(itemDescription));
    }

    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record AuctionVO(@JsonPropertyDescription("玩家") String userName,
        @JsonPropertyDescription("状态") String status, @JsonPropertyDescription("市场信誉") Integer reputation,
        @JsonPropertyDescription("起拍") String startingPrice, @JsonPropertyDescription("一口价") String buyoutPrice,
        @JsonPropertyDescription("最高出价") String topBid, @JsonPropertyDescription("名称") String name,
        @JsonPropertyDescription("规格") String specifications, @JsonPropertyDescription("段位") Integer masteryRank,
        @JsonPropertyDescription("极性") String polarity, @JsonPropertyDescription("词条") List<AuctionStatVO> attributes) {

        /**
         * 将输入对象转换为当前业务数据对象。
         *
         * @param auction 拍卖。
         * @param attributeName 属性名称。
         * @param review 词条复核结果，可能带有和挂牌不同的估算等级。
         * @return 单个市场拍卖的展示内容。
         */
        private static AuctionVO from(WarframeMarketAuctionEntryDTO auction, Function<String, String> attributeName,
            AuctionReviewVO review) {
            AuctionItemDTO auctionItem = auction.item();
            List<String> specs = new ArrayList<>();
            List<AuctionStatVO> stats = review == null ? List.of() : review.attributes();
            if (auctionItem != null) {
                if (auctionItem.modRank() != null)
                    specs.add("等级 " + auctionItem.modRank());
                if (review != null && review.inferredRank() != null)
                    specs.add("词条按 " + review.inferredRank() + " 级估算");
                if (auctionItem.reRolls() != null)
                    specs.add("洗练 " + auctionItem.reRolls());
                if (CharSequenceUtil.isNotBlank(auctionItem.element()))
                    specs.add("元素 " + auctionItem.element());
                if (auctionItem.damage() != null)
                    specs.add("加成 " + auctionItem.damage() + "%");
                if (auctionItem.havingEphemera() != null)
                    specs.add(auctionItem.havingEphemera() ? "有幻纹" : "无幻纹");
                if (CharSequenceUtil.isNotBlank(auctionItem.quirk()))
                    specs.add("怪癖 " + auctionItem.quirk());
                if (review == null)
                    stats = auctionItem.attributes().stream()
                        .map(attribute -> new AuctionStatVO(
                            AuctionStatVO.normalizeName(attributeName.apply(attribute.urlName())), attribute.value(),
                            null, !attribute.positive(), null, null, false))
                        .toList();
            }
            return new AuctionVO(auction.userName(), auction.statusText(), auction.reputation(),
                price(auction.startingPrice()), price(auction.buyoutPrice()), price(auction.topBid()),
                auctionItem == null ? null : auctionItem.name(), String.join("，", specs),
                auctionItem == null ? null : auctionItem.masteryLevel(),
                auctionItem == null ? null : auctionItem.polarity(), stats);
        }

        /**
         * 按订单方向计算当前页面使用的价格摘要。
         *
         * @param price 价格。
         * @return 按订单方向计算当前页面使用的价格摘要对应的文本。
         */
        private static String price(Integer price) {
            return price == null ? null : price + " 白金";
        }
    }

    /** 与挂牌字段并列展示的词条评估和可选推断等级。 */
    public record AuctionReviewVO(List<AuctionStatVO> attributes, Integer inferredRank) {
    }

    /** 紫卡挂牌原值以及同一套卡面规则算出的参考偏差和等级。 */
    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record AuctionStatVO(@JsonPropertyDescription("词条") String name,
        @JsonPropertyDescription("挂牌值") Double value, @JsonPropertyDescription("单位") String unit,
        @JsonPropertyDescription("负面") boolean negative, @JsonPropertyDescription("偏差百分比") Double deviationPercent,
        @JsonPropertyDescription("评级") String grade, @JsonPropertyDescription("区间外") boolean outsideRange) {
        private static final Pattern LEADING_SIGN = Pattern.compile("^[+＋−-]\\s*");

        /** 正负向由挂牌标记单独展示，名称沿用不带符号的词条。 */
        public static String normalizeName(String name) {
            return LEADING_SIGN.matcher(CharSequenceUtil.trimToEmpty(name)).replaceFirst("");
        }
    }
}
