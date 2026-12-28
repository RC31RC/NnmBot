package com.nnm.bot.warframe.persistent.official.repository.reference;

import static com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.METADATA_BKEY;

import com.nnm.bot.warframe.persistent.official.pojo.entity.reference.OfficialLanguageStringRoot;
import jakarta.persistence.criteria.Expression;
import java.util.Collection;
import org.springframework.data.jpa.domain.Specification;

/** 只描述字典匹配条件，实际可见记录由主表的覆盖规则决定。 */
public final class LanguageTextSpecification {
    private LanguageTextSpecification() {}

    /** 先用官方名称索引收窄范围，双语一致性和唯一性由调用方核对。 */
    public static Specification<OfficialLanguageStringRoot> namedSources(Collection<String> englishNames,
        String nameSuffix) {
        return (root, query, builder) -> builder.and(root.get("officialName").in(englishNames),
            builder.like(root.get("bkey"), "%" + nameSuffix));
    }

    /** 只取完整语言键，不按末段模糊匹配其他目录的说明。 */
    public static Specification<OfficialLanguageStringRoot> byKeys(Collection<String> keys) {
        return (root, query, builder) -> root.get("bkey").in(keys);
    }

    /** 使用字面子串匹配，保留跨字段空格，百分号和下划线均不作为通配符。 */
    public static Specification<OfficialLanguageStringRoot> matches(String keyword) {
        return (root, query, builder) -> {
            Expression<String> key = root.get("bkey");
            if (keyword.isBlank())
                return builder.notEqual(key, METADATA_BKEY);
            Expression<String> english = builder.coalesce(root.<String>get("text"), "");
            Expression<String> chinese = builder.coalesce(root.<String>get("zhText"), "");
            Expression<String> line =
                builder.concat(builder.concat(key, " "), builder.concat(builder.concat(english, " "), chinese));
            return builder.and(builder.notEqual(key, METADATA_BKEY),
                builder.gt(builder.locate(builder.lower(line), keyword), 0));
        };
    }
}
