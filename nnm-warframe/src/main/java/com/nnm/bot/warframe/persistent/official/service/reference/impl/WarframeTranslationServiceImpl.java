package com.nnm.bot.warframe.persistent.official.service.reference.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.persistent.official.pojo.dto.reference.LanguageTextDTO;
import com.nnm.bot.warframe.persistent.official.pojo.entity.reference.OfficialLanguageStringRoot;
import com.nnm.bot.warframe.persistent.official.pojo.vo.reference.WarframeTranslationCommandVO.TranslationVO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.reference.WarframeTranslationCommandVO;
import com.nnm.bot.warframe.persistent.official.repository.reference.LanguageTextSpecification;
import com.nnm.bot.warframe.persistent.official.repository.reference.OfficialLanguageStringRepository;
import com.nnm.bot.warframe.persistent.official.service.reference.WarframeTranslationService;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

/** 按语言键或双语文本检索当前采纳的翻译，仅投影命令需要的字段。 */
@Service
public class WarframeTranslationServiceImpl implements WarframeTranslationService {
    private static final int DISPLAY_LIMIT = 20;

    /** 复用官方表的启用和自维护覆盖规则，避免全量装载语言字典。 */
    @Resource
    private OfficialLanguageStringRepository officialLanguageStringRepository;

    /** 多取一条判断是否需要缩小关键词范围，不额外执行计数查询。 */
    @Override
    public WarframeTranslationCommandVO translations(String keyword) {
        String query = keyword == null ? "" : CharSequenceUtil.trim(keyword).toLowerCase(Locale.ROOT);
        Specification<OfficialLanguageStringRoot> criteria =
            officialLanguageStringRepository.preferredEnabled().and(LanguageTextSpecification.matches(query));
        List<LanguageTextDTO> selected = officialLanguageStringRepository.findBy(criteria,
            rows -> rows.as(LanguageTextDTO.class).sortBy(Sort.by("id")).limit(DISPLAY_LIMIT + 1).all());
        List<TranslationVO> entries = new ArrayList<>();
        selected.stream().limit(DISPLAY_LIMIT).forEach(row -> {
            if (CharSequenceUtil.isNotBlank(row.text()))
                entries.add(new TranslationVO(row.bkey(), "en", row.text()));
            if (CharSequenceUtil.isNotBlank(row.zhText()))
                entries.add(new TranslationVO(row.bkey(), "zh", row.zhText()));
        });
        return new WarframeTranslationCommandVO(query, entries,
            selected.size() > DISPLAY_LIMIT ? "本次展示前 20 条，请补充关键词缩小范围" : null);
    }
}
