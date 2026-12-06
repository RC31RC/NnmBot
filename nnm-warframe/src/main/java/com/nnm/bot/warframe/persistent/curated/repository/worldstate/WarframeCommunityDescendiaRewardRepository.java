package com.nnm.bot.warframe.persistent.curated.repository.worldstate;

import com.nnm.bot.warframe.persistent.curated.pojo.dto.worldstate.DescendiaRewardRowDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.entity.worldstate.WarframeCommunityDescendiaReward;
import com.nnm.bot.warframe.persistent.curated.repository.reference.CommunitySpecifications;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** 数据库人工维护的奖池按楼层批量读取。 */
public interface WarframeCommunityDescendiaRewardRepository extends
    JpaRepository<WarframeCommunityDescendiaReward, Long>, JpaSpecificationExecutor<WarframeCommunityDescendiaReward> {
    /**
     * 查找Warframe社区沉沦之地奖励，并按楼层数值升序排序。
     *
     * @return 匹配到的沉沦之地奖励数据行DTO列表
     */
    List<DescendiaRewardRowDTO> findAllProjectedByOrderByFloorNumberAsc();

    /**
     * 按记录键在集合中查找Warframe社区沉沦之地奖励。
     *
     * @param keys 键集合
     * @return 匹配到的沉沦之地奖励数据行DTO列表
     */
    List<DescendiaRewardRowDTO> findAllProjectedByRecordKeyIn(Collection<String> keys);

    /**
     * 按记录键在集合中查找Warframe社区沉沦之地奖励。
     *
     * @param keys 键集合
     * @return 匹配到的Warframe社区沉沦之地奖励列表
     */
    List<WarframeCommunityDescendiaReward> findAllByRecordKeyIn(Collection<String> keys);

    /**
     * query页面。
     *
     * @param keyword 关键词
     * @param page 分页和排序参数
     * @return 带总条目数的当前页结果
     */
    default Page<DescendiaRewardRowDTO> query(String keyword, Pageable page) {
        return findBy(
            CommunitySpecifications.contains(keyword,
                List.of("recordKey", "label", "officialPoolKey", "expectedPoolName", "difficulty")),
            query -> query.as(DescendiaRewardRowDTO.class).page(page));
    }
}
