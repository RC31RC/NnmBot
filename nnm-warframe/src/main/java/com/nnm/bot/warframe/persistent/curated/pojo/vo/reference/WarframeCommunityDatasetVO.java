package com.nnm.bot.warframe.persistent.curated.pojo.vo.reference;

import com.nnm.bot.warframe.persistent.curated.constant.WarframeCommunityMappingScope;
import java.util.List;

/** 社区数据页中的资料分区及可用操作。 */
public record WarframeCommunityDatasetVO(String code, String label, String description, long recordCount,
    boolean editable, List<MappingScopeVO> mappingScopes) {

    /** 表单只使用服务端登记的类型、输入说明及基数约束。 */
    public record MappingScopeVO(String code, String label, String category, String sourceHint, String targetHint,
        boolean multiple, List<String> sources) {
        /** 从当前解析契约生成编辑选项。 */
        public static MappingScopeVO from(WarframeCommunityMappingScope scope) {
            return new MappingScopeVO(scope.code(), scope.label(), scope.category(), scope.sourceHint(),
                scope.targetHint(), scope.multiple(), scope.sources());
        }
    }
}
