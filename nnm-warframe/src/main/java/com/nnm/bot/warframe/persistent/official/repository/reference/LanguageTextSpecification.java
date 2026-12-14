package com.nnm.bot.warframe.persistent.official.repository.reference;

import static com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.METADATA_BKEY;

import com.nnm.bot.warframe.persistent.official.pojo.entity.reference.OfficialLanguageStringRoot;
import jakarta.persistence.criteria.Expression;
import org.springframework.data.jpa.domain.Specification;

/** 只描述字典匹配条件，实际可见记录由主表的覆盖规则决定。 */
public final class LanguageTextSpecification {
    private LanguageTextSpecification() {}

    /** 使用字面子串匹配，保留跨字段空格，百分号和下划线均不作为通配符。 */
    public static Specification<OfficialLanguageStringRoot> matches(String keyword) {
        return (root, query, builder) -> {
            Expression<String> key = root.get("bkey");
            if (keyword.isBlank())
                return builder.notEqual(key, METADATA_BKEY);
            Expression<String> english = builder.coalesce(root.<String>get("text"), "");
            Expression<String> chinese = builder.coalesce(root.<String>get("zhText"), "");
            Expression<String> line = builder.concat(builder.concat(key, " "),
                builder.concat(builder.concat(english, " "), chinese));
            return builder.and(builder.notEqual(key, METADATA_BKEY),
                builder.gt(builder.locate(builder.lower(line), keyword), 0));
        };
    }
}
