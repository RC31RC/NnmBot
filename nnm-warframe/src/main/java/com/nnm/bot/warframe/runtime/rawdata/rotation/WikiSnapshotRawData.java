package com.nnm.bot.warframe.runtime.rawdata.rotation;

import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData.Bonus;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiRotationRawData.Reward;
import java.time.Instant;
import java.util.List;

/** 轮换仓库的版本化文档。整份文档按协议绑定，各页独立校验身份与轮次。 */
public record WikiSnapshotRawData(int schema, List<Report> reports) {
    /** 来源和时刻必须同时匹配当前轮次。 */
    public record Report(String kind, String source, Instant observedAt, Instant expiry, Data data) {
    }

    /** 不同页面分别提供商品、楼层或武器。 */
    public record Data(String dateLabel, List<Reward> offers, List<Level> floors, String batch, List<Bonus> weapons) {
    }

    /** 楼层从 1 开始，普通与钢铁可以分别缺报。 */
    public record Level(int floor, Reward normal, Reward steelPath) {
    }
}
