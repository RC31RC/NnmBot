package com.nnm.bot.warframe.runtime.constant;

/** 独立赏金的官方集团、展示分区与动态补充源范围。 */
public final class WarframeBountyCycleConstants {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private WarframeBountyCycleConstants() {}

    /** 各地区按官方集团身份展示，Oracle 只补已有且已验证的分区。 */
    public enum Syndicate {
        HEX("HexSyndicate", "bounty-cycle-hex", "1999赏金", true),
        ZARIMAN("ZarimanSyndicate", "bounty-cycle-zariman", "扎里曼赏金", true),
        ENTRATI_LAB("EntratiLabSyndicate", "bounty-cycle-cavia", "科维兽赏金", true),
        FORNAX("TauFornaxSyndicate", "bounty-cycle-fornax", "Tau 赏金", false);

        private final String code;
        private final String sectionKey;
        private final String title;
        private final boolean oracleJobs;

        /**
         * 初始化集团持有的状态与依赖。
         *
         * @param code 协议或业务定义中的编码
         * @param sectionKey 分区键
         * @param title 标题
         * @param oracleJobs Oracle 是否提供该集团的本轮任务明细
         */
        Syndicate(String code, String sectionKey, String title, boolean oracleJobs) {
            this.code = code;
            this.sectionKey = sectionKey;
            this.title = title;
            this.oracleJobs = oracleJobs;
        }

        /** @param code 官方集团代码；@return 属于当前集团时为真。 */
        public boolean matches(String code) {
            return this.code.equals(code);
        }

        /** @return 官方动态数据中的集团代码。 */
        public String code() {
            return code;
        }

        /** @return 管理端独立赏金分区的稳定编码。 */
        public String sectionKey() {
            return sectionKey;
        }

        /** @param sectionKey 管理端分区键；@return 对应集团或空。 */
        public static Syndicate fromSectionKey(String sectionKey) {
            for (Syndicate syndicate : values())
                if (syndicate.sectionKey.equals(sectionKey))
                    return syndicate;
            return null;
        }

        /** @return 当前地区赏金的中文标题。 */
        public String title() {
            return title;
        }

        /** @param code 官方集团代码；@return 已支持的集团或空。 */
        public static Syndicate fromCode(String code) {
            for (Syndicate value : values())
                if (value.matches(code))
                    return value;
            return null;
        }

        /** @param code 官方集团代码；@return 已登记独立赏金分区时为真。 */
        public static boolean supports(String code) {
            return fromCode(code) != null;
        }

        /** @param code 官方集团代码；@return Oracle 已验证提供任务明细时为真。 */
        public static boolean supportsOracleJobs(String code) {
            Syndicate syndicate = fromCode(code);
            return syndicate != null && syndicate.oracleJobs;
        }
    }

}
