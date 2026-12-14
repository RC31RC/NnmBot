package com.nnm.bot.warframe.runtime.constant;

/** 排行统计的强化等级和排序口径。 */
public final class WarframeRankingOptions {
    private WarframeRankingOptions() {
    }

    /** 使用独立采样的强化等级，普通商品始终读取没有等级的成交。 */
    public enum Rank {
        ZERO("0级"), MAX("满级");

        private final String label;

        Rank(String label) {
            this.label = label;
        }

        /** @return 规则对应的命令关键词。 */
        public String label() {
            return label;
        }
    }

    /** 市场按北京时间当日和最近七个完整成交日发布两种独立口径。 */
    public enum Period {
        TODAY("今日"), WEEK("七日");

        private final String label;

        /** @param label 命令关键词。 */
        Period(String label) {
            this.label = label;
        }

        /** @return 命令关键词。 */
        public String label() {
            return label;
        }
    }

    /** 普通商品使用成交统计，紫卡使用挂牌价格样本。 */
    public enum Metric {
        WEIGHTED("加权"), MINIMUM("最低"), VOLUME("成交量"), MEDIAN("中位价");

        private final String label;

        Metric(String label) {
            this.label = label;
        }

        /** @return 规则对应的命令关键词。 */
        public String label() {
            return label;
        }

        /** @return 是否用于紫卡挂牌采样。 */
        public boolean riven() {
            return this == MEDIAN;
        }
    }
}
