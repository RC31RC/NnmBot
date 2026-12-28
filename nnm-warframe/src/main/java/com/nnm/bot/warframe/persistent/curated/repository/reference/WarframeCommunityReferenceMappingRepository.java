package com.nnm.bot.warframe.persistent.curated.repository.reference;

import com.nnm.bot.warframe.persistent.curated.pojo.query.reference.WarframeCommunityQuery;
import org.springframework.data.jpa.domain.Specification;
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

    /** 批量校验写入后同一作用域中的来源及候选是否冲突。 */
    List<WarframeCommunityReferenceMappingDTO> findAllProjectedByMappingScopeIn(Collection<String> scopes);

    /** 将精确作用域和关键词一起交给数据库筛选，分页统计与列表保持一致。 */
    default Page<WarframeCommunityReferenceMappingDTO> query(WarframeCommunityQuery filter, Pageable pageable) {
        Specification<WarframeCommunityReferenceMapping> criteria = CommunitySpecifications
            .contains(filter == null ? null : filter.keyword(), List.of("mappingScope", "sourceKey", "targetKey"));
        if (filter != null && filter.mappingScope() != null && !filter.mappingScope().isBlank())
            criteria =
                criteria.and((root, query, builder) -> builder.equal(root.get("mappingScope"), filter.mappingScope()));
        return findBy(criteria, query -> query.as(WarframeCommunityReferenceMappingDTO.class).page(pageable));
    }
}
