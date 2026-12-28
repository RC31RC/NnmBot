package com.nnm.bot.warframe.persistent.official.service.reference.impl;

import static com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain.LANGUAGE_STRING;
import static com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialValues.first;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.constant.WarframeDatasetCacheNames;
import com.nnm.bot.warframe.persistent.official.pojo.dto.reference.DropSourceNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.reference.LanguageTextDTO;
import com.nnm.bot.warframe.persistent.official.pojo.entity.reference.OfficialLanguageStringRoot;
import com.nnm.bot.warframe.persistent.official.pojo.vo.reference.WarframeTranslationCommandVO.TranslationVO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.reference.WarframeTranslationCommandVO;
import com.nnm.bot.warframe.persistent.official.repository.reference.LanguageTextSpecification;
import com.nnm.bot.warframe.persistent.official.repository.reference.OfficialLanguageStringRepository;
import com.nnm.bot.warframe.persistent.official.service.reference.WarframeTranslationService;
import com.nnm.bot.warframe.runtime.cache.dataset.WarframeDatasetCache;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

/** 按语言键或双语文本检索当前采纳的翻译，仅投影命令需要的字段。 */
@Service
public class WarframeTranslationServiceImpl implements WarframeTranslationService {
    private static final int DISPLAY_LIMIT = 20;

    private static final String NAME_SUFFIX = "Name";
    private static final String DESCRIPTION_SUFFIX = "Desc";

    /** 说明独立跟随语言表版本失效，不能固化在掉落表快照内。 */
    @Resource
    private WarframeDatasetCache warframeDatasetCache;

    /** 复用官方表的启用和自维护覆盖规则，避免全量装载语言字典。 */
    @Resource
    private OfficialLanguageStringRepository officialLanguageStringRepository;

    /** {@inheritDoc} */
    @Override
    public Map<DropSourceNameDTO, String> dropSourceDescriptions(Collection<DropSourceNameDTO> sources) {
        return warframeDatasetCache.records(WarframeDatasetCacheNames.official(LANGUAGE_STRING), sources,
            this::loadDropSourceDescriptions);
    }

    /** 只按完整同路径 Name / Desc 取原文。多个名称键命中时，即使仅一条有说明也不猜测。 */
    private Map<DropSourceNameDTO, String> loadDropSourceDescriptions(Collection<DropSourceNameDTO> sources) {
        List<String> englishNames = sources.stream().map(DropSourceNameDTO::english).distinct().toList();
        Map<DropSourceNameDTO, String> descriptionKeys = new HashMap<>();
        for (LanguageTextDTO name : languageTexts(LanguageTextSpecification.namedSources(englishNames, NAME_SUFFIX))) {
            DropSourceNameDTO source = new DropSourceNameDTO(name.text(), name.zhText());
            String stem = name.bkey().substring(0, name.bkey().length() - NAME_SUFFIX.length());
            if (sources.contains(source) && stem.startsWith("/") && !stem.endsWith("/"))
                descriptionKeys.merge(source, stem + DESCRIPTION_SUFFIX, (previous, duplicate) -> "");
        }
        descriptionKeys.values().removeIf(String::isEmpty);
        if (descriptionKeys.isEmpty())
            return Map.of();

        Map<String, String> descriptions = new HashMap<>();
        for (LanguageTextDTO row : languageTexts(LanguageTextSpecification.byKeys(descriptionKeys.values()))) {
            String text = first(row.zhText(), row.text());
            if (CharSequenceUtil.isNotBlank(text) && !text.startsWith("/Lotus/"))
                descriptions.put(row.bkey(), text);
        }
        Map<DropSourceNameDTO, String> matches = new HashMap<>();
        descriptionKeys.forEach((source, key) -> {
            if (descriptions.containsKey(key))
                matches.put(source, descriptions.get(key));
        });
        return matches;
    }

    /** 两批轻量投影共享同一套启用与自维护覆盖规则，不加载实体或字典全文。 */
    private List<LanguageTextDTO> languageTexts(Specification<OfficialLanguageStringRoot> condition) {
        return officialLanguageStringRepository.findBy(
            officialLanguageStringRepository.preferredEnabled().and(condition),
            rows -> rows.as(LanguageTextDTO.class).all());
    }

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
