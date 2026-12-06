package com.nnm.bot.warframe.persistent.curated.repository.reference;

import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityReferenceMappingDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.entity.reference.WarframeCommunityReferenceMapping;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** 独立读取社区解析映射，运行时按作用域建立索引。 */
public interface WarframeCommunityReferenceMappingRepository
    extends JpaRepository<WarframeCommunityReferenceMapping, Long>,
    JpaSpecificationExecutor<WarframeCommunityReferenceMapping> {
    /**
     * 按记录键在集合中查找Warframe社区引用映射。
     *
     * @param keys 键集合
     * @return 匹配到的Warframe社区引用映射列表
     */
    List<WarframeCommunityReferenceMapping> findAllByRecordKeyIn(Collection<String> keys);

    /**
     * 按记录键在集合中查找Warframe社区引用映射。
     *
     * @param keys 键集合
     * @return 匹配到的Warframe社区引用映射DTO列表
     */
    List<WarframeCommunityReferenceMappingDTO> findAllProjectedByRecordKeyIn(Collection<String> keys);

    /**
     * 查找Warframe社区引用映射，并按记录键升序排序。
     *
     * @return 匹配到的Warframe社区引用映射DTO列表
     */
    List<WarframeCommunityReferenceMappingDTO> findAllProjectedByOrderByRecordKeyAsc();

    /**
     * query页面。
     *
     * @param keyword 关键词
     * @param pageable 分页和排序参数
     * @return 带总条目数的当前页结果
     */
    default Page<WarframeCommunityReferenceMappingDTO> query(String keyword, Pageable pageable) {
        return findBy(CommunitySpecifications.contains(keyword, List.of("mappingScope", "sourceKey", "targetKey")),
            query -> query.as(WarframeCommunityReferenceMappingDTO.class).page(pageable));
    }
}
