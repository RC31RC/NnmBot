package com.nnm.bot.warframe.persistent.curated.repository.reference;

import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityRivenSpliceDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.entity.reference.WarframeCommunityRivenSplice;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** 独立查询社区维护的裂罅融合规则。 */
public interface WarframeCommunityRivenSpliceRepository
    extends JpaRepository<WarframeCommunityRivenSplice, Long>, JpaSpecificationExecutor<WarframeCommunityRivenSplice> {
    List<WarframeCommunityRivenSplice> findAllByRecordKeyIn(Collection<String> keys);

    List<WarframeCommunityRivenSpliceDTO> findAllProjectedByRecordKeyIn(Collection<String> keys);

    List<WarframeCommunityRivenSpliceDTO> findAllProjectedByOrderByRecordKeyAsc();

    /**
     * 查询按武器范围或词条代码命中的配方。
     *
     * @param keyword 搜索内容
     * @param pageable 分页与排序
     * @return 融合配方页
     */
    default Page<WarframeCommunityRivenSpliceDTO> query(String keyword, Pageable pageable) {
        return findBy(
            CommunitySpecifications.contains(keyword,
                List.of("weaponFamily", "firstAttribute", "secondAttribute", "resultAttribute")),
            query -> query.as(WarframeCommunityRivenSpliceDTO.class).page(pageable));
    }
}
