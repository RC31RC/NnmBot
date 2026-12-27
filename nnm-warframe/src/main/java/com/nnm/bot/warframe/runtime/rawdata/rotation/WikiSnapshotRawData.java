package com.nnm.bot.warframe.runtime.rawdata.rotation;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.util.TokenBuffer;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData.Bonus;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData.Reward;
import java.time.Instant;
import java.util.List;

/** 轮换仓库的版本化文档。先分组，再独立绑定每组的时间和业务字段。 */
public record WikiSnapshotRawData(int schema, List<TokenBuffer> reports) {
    /** 首次只绑定分组名，其他字段的格式错误也不能掩盖重复身份。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Identity(String kind) {
    }

    /** 来源和时刻必须同时匹配当前轮次。 */
    public record Report(String kind, String source, Instant observedAt, Instant expiry, TokenBuffer data) {
    }

    /** 一次发布中的各组只共享有效期，互不依赖对方的商品结构。 */
    public sealed interface Observation permits WikiRotationRawData, Wares {
        /** 返回该组独立的失效时间。 */
        Instant expiry();
    }

    /** 娜塔喀萨每周的实际兑换清单。 */
    public record Wares(Instant expiry, List<Ware> offers) implements Observation {
    }

    /** 页面上报的更新日期可能省略年份。 */
    public record WaresPage(String dateLabel, List<Ware> offers) {
    }

    /** count 为每份数量，multiplier 为份数。材料按页面列出的数量保留。 */
    public record Ware(String name, int count, int multiplier, List<Reward> costs) {
        /** 缓存中的材料不允许被调用方修改。 */
        public Ware {
            costs = List.copyOf(costs);
        }
    }

    /** 不同页面分别提供商品、楼层或武器。 */
    public record Data(String dateLabel, List<Reward> offers, List<Level> floors, String batch, List<Bonus> weapons) {
    }

    /** 楼层从 1 开始，普通与钢铁可以分别缺报。 */
    public record Level(int floor, Reward normal, Reward steelPath) {
    }
}
