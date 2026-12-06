package com.nnm.bot.warframe.persistent.curated.service.reference.impl;

import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeWikiPageDTO;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/** 验证 Wiki 检索只用受管页名及其关联别名。 */
@ExtendWith(MockitoExtension.class)
class WarframeWikiSearchServiceImplTest {
    @Mock
    private WarframeCommunityCatalogService warframeCommunityCatalogService;
    @InjectMocks
    private WarframeWikiSearchServiceImpl wikiSearch;

    @Test
    void ranksExactWikiAliasBeforePartialNamesAndDeduplicatesOnePage() {
        when(warframeCommunityCatalogService.termTargets())
            .thenReturn(Map.of("福马", List.of("Forma"), "暗影福马", List.of("Umbra Forma"),
                "umbraforma", List.of("Umbra_Forma")));

        assertThat(wikiSearch.search("福马")).extracting(WarframeWikiPageDTO::pageTitle)
            .containsExactly("Forma", "Umbra Forma");
    }

    @Test
    void resolvesSpellingMistakeAgainstVerifiedWikiTitles() {
        when(warframeCommunityCatalogService.termTargets())
            .thenReturn(Map.of("nukor", List.of("努寇微波枪"), "okina", List.of("翁")));

        assertThat(wikiSearch.search("努倭寇微波枪")).containsExactly(new WarframeWikiPageDTO("努寇微波枪"));
    }

    @Test
    void keepsEditBoundaryAndStableTieOrder() {
        when(warframeCommunityCatalogService.termTargets())
            .thenReturn(Map.of("abd", List.of("Zulu"), "axc", List.of("Alpha"), "ablonger", List.of("Prefix")));

        assertThat(wikiSearch.search("ABC")).extracting(WarframeWikiPageDTO::pageTitle)
            .containsExactly("Alpha", "Zulu", "Prefix");
        assertThat(wikiSearch.search("AB")).extracting(WarframeWikiPageDTO::pageTitle)
            .containsExactly("Zulu", "Prefix");
    }

    @Test
    void returnsVerifiedBatteryPagesEvenWhenTheShortQueryMatchesAnExactAlias() {
        when(warframeCommunityCatalogService.termTargets()).thenReturn(Map.of(
            "电池", List.of("Orokin电池"), "奥罗金电池", List.of("Orokin电池"), "orokincell", List.of("Orokin电池"),
            "砖瓦匠缈子电池", List.of("缈子电池"), "powercell", List.of("能量电池"), "电弧", List.of("电弧")));
        when(warframeCommunityCatalogService.aliasTargets()).thenReturn(Map.of("任务电池", List.of("Powercell")));

        assertThat(wikiSearch.search("电池")).extracting(WarframeWikiPageDTO::pageTitle)
            .containsExactly("Orokin电池", "缈子电池", "能量电池");
        assertThat(wikiSearch.search("奥罗金电池")).first().isEqualTo(new WarframeWikiPageDTO("Orokin电池"));
        assertThat(wikiSearch.search("Orokin Cell")).first().isEqualTo(new WarframeWikiPageDTO("Orokin电池"));
    }

    @Test
    void retainsContainsAndSpellingMatchesAlongsideAnExactMatch() {
        when(warframeCommunityCatalogService.termTargets()).thenReturn(Map.of(
            "abc", List.of("Exact"), "abcde", List.of("Fragment"), "abd", List.of("Edit"),
            "ablonger", List.of("Prefix")));

        assertThat(wikiSearch.search("ABC")).extracting(WarframeWikiPageDTO::pageTitle)
            .containsExactly("Exact", "Fragment", "Edit", "Prefix");
    }

    @Test
    void keepsShortenedPrefixFallbackWhenStrongMatchesAreAbsent() {
        when(warframeCommunityCatalogService.termTargets())
            .thenReturn(Map.of("暗影纤维", List.of("暗影纤维"), "冰雪寒霜", List.of("Frost")));

        assertThat(wikiSearch.search("暗影福马传说")).containsExactly(new WarframeWikiPageDTO("暗影纤维"));
    }

    @Test
    void resolvesCommunityAliasOnlyWhenItsTargetIsInTheWikiIndex() {
        when(warframeCommunityCatalogService.termTargets())
            .thenReturn(Map.of("圣剑", List.of("Excalibur"), "圣装圣剑", List.of("Excalibur/Prime")));
        when(warframeCommunityCatalogService.aliasTargets())
            .thenReturn(Map.of("咖喱", List.of("Excalibur", "某个官方物品"), "没收录", List.of("某个官方物品")));

        assertThat(wikiSearch.search("咖喱")).containsExactly(new WarframeWikiPageDTO("Excalibur"));
        assertThat(wikiSearch.search("Excalibur Prime")).containsExactly(new WarframeWikiPageDTO("Excalibur/Prime"));
        assertThat(wikiSearch.search("没收录")).isEmpty();
        assertThat(wikiSearch.search("/Lotus/Items/SomeItem")).isEmpty();
    }

    @Test
    void neverUsesSpecialSearchPagesOrMalformedTargetsAsArticles() {
        when(warframeCommunityCatalogService.termTargets()).thenReturn(Map.of(
            "搜索", List.of("Special:Search", "特殊：搜索"),
            "任意地址", List.of("https://example.org/path", "../index.php")));

        assertThat(wikiSearch.search("搜索")).isEmpty();
        assertThat(wikiSearch.search("任意地址")).isEmpty();
    }

    @Test
    void confirmedTitlesPreserveActivityPrefixAndResolveTheRightWeapon() {
        when(warframeCommunityCatalogService.termTargets())
            .thenReturn(Map.ofEntries(Map.entry("ocucor", List.of("视使之触")), Map.entry("视使之触", List.of("视使之触")),
                Map.entry("雪藏的恩怨", List.of("行动代号：雪藏的恩怨")), Map.entry("guandaoprime", List.of("关刀Prime")),
                Map.entry("关刀", List.of("关刀")), Map.entry("kuvanukor", List.of("赤毒努寇微波枪")),
                Map.entry("nukor", List.of("努寇微波枪")), Map.entry("noctua", List.of("夜枭（武器）")),
                Map.entry("夜枭", List.of("夜枭")), Map.entry("夜枭(武器)", List.of("夜枭（武器）"))));

        assertThat(wikiSearch.search("Ocucor")).containsExactly(new WarframeWikiPageDTO("视使之触"));
        assertThat(wikiSearch.search("雪藏的恩怨")).containsExactly(new WarframeWikiPageDTO("行动代号：雪藏的恩怨"));
        assertThat(wikiSearch.search("Guandao Prime")).containsExactly(new WarframeWikiPageDTO("关刀Prime"));
        assertThat(wikiSearch.search("Kuva Nukor")).containsExactly(new WarframeWikiPageDTO("赤毒努寇微波枪"));
        assertThat(wikiSearch.search("Nukor")).extracting(WarframeWikiPageDTO::pageTitle)
            .containsExactly("努寇微波枪", "赤毒努寇微波枪");
        assertThat(wikiSearch.search("Noctua")).containsExactly(new WarframeWikiPageDTO("夜枭（武器）"));
        assertThat(wikiSearch.search("夜枭")).extracting(WarframeWikiPageDTO::pageTitle).containsExactly("夜枭", "夜枭（武器）");
    }
}
