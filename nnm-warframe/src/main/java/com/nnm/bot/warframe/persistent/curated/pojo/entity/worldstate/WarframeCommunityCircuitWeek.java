package com.nnm.bot.warframe.persistent.curated.pojo.entity.worldstate;

import com.nnm.bot.warframe.persistent.curated.constant.WarframeCircuitRotationTrack;
import com.nnm.bot.warframe.persistent.curated.pojo.entity.reference.WarframeCommunityRow;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 受管回廊循环的一周，按游戏内顺序保存战甲或武器的官方身份。 */
@Getter
@Setter
@Entity
@Table(name = "wf_community_circuit_week")
public class WarframeCommunityCircuitWeek extends WarframeCommunityRow {
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private WarframeCircuitRotationTrack track;

    @Column(name = "week_number", nullable = false)
    private int weekNumber;

    /** JSON 数组元素是对应官方数据域的业务键。 */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "item_keys", nullable = false, columnDefinition = "jsonb")
    private List<String> itemKeys;
}
