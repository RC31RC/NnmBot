package com.nnm.bot.warframe.persistent.curated.repository.worldstate;

import com.nnm.bot.warframe.persistent.curated.constant.WarframeCircuitRotationTrack;
import com.nnm.bot.warframe.persistent.curated.pojo.entity.worldstate.WarframeCommunityCircuitWeek;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** 按轨道和周编号读取与维护回廊循环。 */
public interface WarframeCommunityCircuitWeekRepository extends JpaRepository<WarframeCommunityCircuitWeek, Long> {
    /** @return 两条轨道按周升序排列的配置。 */
    List<WarframeCommunityCircuitWeek> findAllByOrderByTrackAscWeekNumberAsc();

    /** @return 指定轨道按周升序排列的循环。 */
    List<WarframeCommunityCircuitWeek> findAllByTrackOrderByWeekNumberAsc(WarframeCircuitRotationTrack track);

    /** @return 唯一的一周配置，未建立时为空。 */
    Optional<WarframeCommunityCircuitWeek> findByTrackAndWeekNumber(WarframeCircuitRotationTrack track, int weekNumber);

    /** @return 该轨道最后一周，用于顺序追加。 */
    Optional<WarframeCommunityCircuitWeek> findFirstByTrackOrderByWeekNumberDesc(WarframeCircuitRotationTrack track);
}
