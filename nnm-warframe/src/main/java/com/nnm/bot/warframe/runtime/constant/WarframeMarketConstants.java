package com.nnm.bot.warframe.runtime.constant;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.error.ErrorCode;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene;
import java.time.ZoneId;
import java.util.regex.Pattern;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/** 同一业务域的稳定枚举；持久化值与 API 枚举字符串保持不变。 */
public final class WarframeMarketConstants {
    /** 市场目录以此后缀标记整套商品。 */
    public static final String SET_SUFFIX = "_set";
    /** 控制一张批量查价图最多承载的待查物品数。 */
    public static final int BATCH_PRICE_LIMIT = 30;
    /** 紫卡历史的日界线与夜间采样计划使用同一时区。 */
    public static final String MARKET_HISTORY_ZONE_ID = "Asia/Shanghai";
    public static final ZoneId MARKET_HISTORY_ZONE = ZoneId.of(MARKET_HISTORY_ZONE_ID);
    /** 市场价格榜每日采样和启动补跑共用北京时间五点的轮次边界。 */
    public static final int RANKING_REFRESH_HOUR = 5;
    public static final String RANKING_DAILY_CRON = "0 0 " + RANKING_REFRESH_HOUR + " * * *";

    /** 普通市场订单与商品走势的独立模板。 */
    @Getter
    @RequiredArgsConstructor
    public enum ReplyScene implements CommandTemplateScene {
        PRODUCT_TREND("product-trend", "商品价格走势");

        private final String code;
        private final String label;

        /**
         * 提供稳定编码。
         *
         * @return 稳定编码
         */
        @Override
        public String code() {
            return code;
        }

        /**
         * 提供展示标签。
         *
         * @return 展示标签
         */
        @Override
        public String label() {
            return label;
        }
    }

    /** 市场成交统计的窗口及桶间隔。 */
    public enum TrendWindow {
        HOURS_48, DAYS_90
    }

    /**
     * 禁止实例化，仅通过本类的静态方法使用此能力。
     */
    private WarframeMarketConstants() {}

    public enum OrderFilter {
        ALL, BUY, SELL;

        /**
         * 判断输入是否属于当前处理器允许的业务范围。
         *
         * @param type 目标业务类型。
         * @return 满足输入是否属于当前处理器允许的业务范围时为真，否则为假。
         */
        public boolean accepts(String type) {
            return ("buy".equals(type) || "sell".equals(type)) && (this == ALL || name().equalsIgnoreCase(type));
        }
    }

    /** 在线市场状态的代码与玩家可读文案。 */
    public enum PresenceStatus {
        ONLINE("online", "在线", true), IN_GAME("ingame", "游戏中", true), OFFLINE("offline", "离线", false),
        UNKNOWN("", null, true);

        private final String code;
        private final String label;
        private final boolean visible;

        /**
         * 初始化{@code Presence}状态持有的状态与依赖。
         *
         * @param code 协议或业务定义中的编码
         * @param label 标签
         * @param visible {@code visible}
         */
        PresenceStatus(String code, String label, boolean visible) {
            this.code = code;
            this.label = label;
            this.visible = visible;
        }

        /** @param value 市场上游状态代码；@return 对应状态，未知代码返回 UNKNOWN。 */
        public static PresenceStatus fromCode(String value) {
            if (value != null)
                for (PresenceStatus status : values())
                    if (status.code.equalsIgnoreCase(value))
                        return status;
            return UNKNOWN;
        }

        /** @param raw 上游原始状态；@return 中文状态或未识别的原始值。 */
        public String displayText(String raw) {
            return label == null ? raw : label;
        }

        /** @return 是否保留该状态的订单。 */
        public boolean isVisible() {
            return visible;
        }
    }

    /** 市场拍卖目录支持的上游类型；保留协议小写值。 */
    @Getter
    @RequiredArgsConstructor
    public enum AuctionType {
        RIVEN("riven"), LICH("lich"), SISTER("sister");

        private final String code;

        /**
         * 判断输入是否为本项目支持的拍卖类型。
         *
         * @param value 上游拍卖类型代码。
         * @return 属于受支持的拍卖类型时为真。
         */
        public static boolean supports(String value) {
            for (AuctionType type : values()) {
                if (type.code.equals(value)) {
                    return true;
                }
            }
            return false;
        }
    }

    /** 拍卖搜索按一口价取最高或最低的窗口。 */
    @Getter
    @RequiredArgsConstructor
    public enum AuctionPriceSort {
        HIGHEST_FIRST("price_desc"), LOWEST_FIRST("price_asc");

        private final String code;
    }

    /** 拍卖武器解析允许使用的最宽匹配阶段。 */
    public enum WeaponNameMatch {
        EXACT, FRAGMENT, TYPO
    }

    /** 普通市场的候选优先级，从较明确的查询意图开始。 */
    public enum MarketProductIntent {
        PRIME_FAMILY, EXACT_NAME, SEARCH
    }

    /** 普通市场名称匹配的强度，从未命中到完整命中。 */
    public enum MarketNameMatch {
        NONE, SUBSEQUENCE, CONTAINS, EXACT
    }

    /** 查询意图和名称强度相同时，优先选择的普通市场商品类别。 */
    public enum MarketProductKind {
        SET, PRIME, OTHER
    }

    /** 仅用于将紫卡搜索拆成两个不重叠的高价窗口，覆盖协议允许的段位。 */
    @Getter
    @RequiredArgsConstructor
    public enum RivenMasteryWindow {
        LOWER(7, 12), UPPER(13, 16);

        private final int minimum;
        private final int maximum;

        /**
         * 核对挂牌所在的采样窗口。
         *
         * @param masteryLevel 挂牌所需的游戏账号段位
         * @return 段位处于当前窗口时为真
         */
        public boolean contains(Integer masteryLevel) {
            return masteryLevel != null && masteryLevel >= minimum && masteryLevel <= maximum;
        }
    }

    /** 市场模块的上游协议故障。 */
    @Getter
    @RequiredArgsConstructor
    public enum MarketErrorCode implements ErrorCode {
        RESPONSE_INVALID(502, "市场上游数据格式异常，请稍后重试", HttpStatus.BAD_GATEWAY),
        STATISTICS_UNAVAILABLE(503160, "该商品暂时没有可用的成交统计", HttpStatus.SERVICE_UNAVAILABLE),
        STATISTICS_RATE_LIMITED(429160, "市场成交统计请求已限流，请稍后查询", HttpStatus.TOO_MANY_REQUESTS),
        ITEM_NOT_FOUND(404160, "Warframe Market 没有对应的商品", HttpStatus.NOT_FOUND),
        UNSUPPORTED_AUCTION_TYPE(400160, "不支持的拍卖类型", HttpStatus.BAD_REQUEST),
        RIVEN_AUCTION_WEAPON_NOT_FOUND(404161, "没有找到对应的拍卖武器，请检查武器名称", HttpStatus.NOT_FOUND),
        RIVEN_NEGATIVE_ATTRIBUTE_EMPTY(400161, "负面词条不能为空", HttpStatus.BAD_REQUEST),
        RIVEN_AUCTION_ATTRIBUTE_UNKNOWN(400162, "无法识别词条，请检查或在管理端维护别名", HttpStatus.BAD_REQUEST),
        RIVEN_AUCTION_ATTRIBUTE_AMBIGUOUS(409161, "词条存在多个候选，请使用完整词条名称", HttpStatus.CONFLICT),
        RIVEN_AUCTION_ATTRIBUTES_INVALID(400163, "紫卡最多指定三个不同正面词条和一个负面词条，正负词条不能重复",
            HttpStatus.BAD_REQUEST),
        BATCH_PRICE_IMAGE_UNREADABLE(400164, "截图中没有读到物品名称，请裁剪物品区域或改用文字查价", HttpStatus.BAD_REQUEST),
        BATCH_PRICE_ITEMS_TOO_MANY(400165, "一次最多查询 30 个不同名称，请分批查询", HttpStatus.BAD_REQUEST);

        private static final int MAX_ATTRIBUTE_HINT_LENGTH = 48;
        private static final Pattern NON_ATTRIBUTE_HINT =
            Pattern.compile("[^\\p{L}\\p{N}_/,+-]");

        private final int code;
        private final String message;
        private final HttpStatus status;

        /**
         * 展示条件错误，允许提示经过字符过滤和限长的词段。
         *
         * @param attributeToken 导致条件错误的玩家输入词段，可为空
         * @return 可直接展示的错误文案
         */
        public String describeRivenAuctionCondition(String attributeToken) {
            String sourceHint = CharSequenceUtil.subPre(CharSequenceUtil.nullToEmpty(attributeToken),
                MAX_ATTRIBUTE_HINT_LENGTH);
            String safeHint = NON_ATTRIBUTE_HINT.matcher(sourceHint).replaceAll("");
            return safeHint.isEmpty() ? message : message + "：" + safeHint;
        }
    }
}
