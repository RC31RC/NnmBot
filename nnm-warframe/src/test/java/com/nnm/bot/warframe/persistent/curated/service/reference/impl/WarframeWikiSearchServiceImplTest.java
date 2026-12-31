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

    /** 同页短名可用于目录复核。多义词不能反向扩张，社区快照更换后旧入口立即失效。 */
    @Test
    void projectsOnlyUnambiguousTermsFromCurrentSnapshot() {
        Map<String, List<String>> terms = Map.of("profittaker", List.of("利润收割者圆蛛"), "圆蛛", List.of("利润收割者圆蛛", "剥削者圆蛛"));
        when(warframeCommunityCatalogService.termTargets()).thenReturn(terms);
        when(warframeCommunityCatalogService.aliasTargets()).thenReturn(Map.of("大蜘蛛", List.of("利润收割者圆蛛")));
        assertThat(wikiSearch.equivalentKeys("大蜘蛛")).containsExactly("利润收割者圆蛛", "profittaker");
        assertThat(wikiSearch.equivalentKeys("圆蛛")).isEmpty();
        assertThat(wikiSearch.equivalentKeys("Profit-Take")).isEmpty();
        when(warframeCommunityCatalogService.termTargets()).thenReturn(Map.of("新入口", List.of("利润收割者圆蛛")));
        assertThat(wikiSearch.equivalentKeys("大蜘蛛")).containsExactly("利润收割者圆蛛", "新入口");
    }

    @Test
    void ranksExactWikiAliasBeforePartialNamesAndDeduplicatesOnePage() {
        when(warframeCommunityCatalogService.termTargets()).thenReturn(
            Map.of("福马", List.of("Forma"), "暗影福马", List.of("Umbra Forma"), "umbraforma", List.of("Umbra_Forma")));

        assertThat(wikiSearch.search("福马")).extracting(WarframeWikiPageDTO::pageTitle).containsExactly("Forma",
            "Umbra Forma");
    }

    /** 两字错别字可给出对应 Wiki 链接，不会变成可自动读取的精确命中。 */
    @Test
    void suggestsVerifiedAliasesAndArcaneTitlesWithoutChangingExactIdentity() {
        when(warframeCommunityCatalogService.termTargets())
            .thenReturn(Map.of("mirage", List.of("Mirage"), "热学", List.of("热学赋能"), "热火", List.of("热火赋能")));
        when(warframeCommunityCatalogService.aliasTargets()).thenReturn(Map.of("小丑", List.of("Mirage")));
        assertThat(wikiSearch.search("小仇")).containsExactly(new WarframeWikiPageDTO("Mirage"));
        assertThat(wikiSearch.search("热雪")).containsExactly(new WarframeWikiPageDTO("热学赋能"));
        assertThat(wikiSearch.search("赋能·热学")).containsExactly(new WarframeWikiPageDTO("热学赋能"));
        assertThat(wikiSearch.findExactTitles("热雪")).isEmpty();
        assertThat(wikiSearch.equivalentKeys("小仇")).isEmpty();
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

        assertThat(wikiSearch.search("ABC")).extracting(WarframeWikiPageDTO::pageTitle).containsExactly("Alpha", "Zulu",
            "Prefix");
        assertThat(wikiSearch.search("AB")).extracting(WarframeWikiPageDTO::pageTitle).containsExactly("Zulu",
            "Prefix");
    }

    @Test
    void returnsVerifiedBatteryPagesEvenWhenTheShortQueryMatchesAnExactAlias() {
        when(warframeCommunityCatalogService.termTargets())
            .thenReturn(Map.of("电池", List.of("Orokin电池"), "奥罗金电池", List.of("Orokin电池"), "orokincell",
                List.of("Orokin电池"), "砖瓦匠缈子电池", List.of("缈子电池"), "powercell", List.of("能量电池"), "电弧", List.of("电弧")));
        when(warframeCommunityCatalogService.aliasTargets()).thenReturn(Map.of("任务电池", List.of("Powercell")));

        assertThat(wikiSearch.search("电池")).extracting(WarframeWikiPageDTO::pageTitle).containsExactly("Orokin电池",
            "缈子电池", "能量电池");
        assertThat(wikiSearch.search("奥罗金电池")).first().isEqualTo(new WarframeWikiPageDTO("Orokin电池"));
        assertThat(wikiSearch.search("Orokin Cell")).first().isEqualTo(new WarframeWikiPageDTO("Orokin电池"));
    }

    @Test
    void retainsContainsAndSpellingMatchesAlongsideAnExactMatch() {
        when(warframeCommunityCatalogService.termTargets()).thenReturn(Map.of("abc", List.of("Exact"), "abcde",
            List.of("Fragment"), "abd", List.of("Edit"), "ablonger", List.of("Prefix")));

        assertThat(wikiSearch.search("ABC")).extracting(WarframeWikiPageDTO::pageTitle).containsExactly("Exact",
            "Fragment", "Edit", "Prefix");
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
        when(warframeCommunityCatalogService.termTargets()).thenReturn(Map.of("搜索", List.of("Special:Search", "特殊：搜索"),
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
        assertThat(wikiSearch.search("Nukor")).extracting(WarframeWikiPageDTO::pageTitle).containsExactly("努寇微波枪",
            "赤毒努寇微波枪");
        assertThat(wikiSearch.search("Noctua")).containsExactly(new WarframeWikiPageDTO("夜枭（武器）"));
        assertThat(wikiSearch.search("夜枭")).extracting(WarframeWikiPageDTO::pageTitle).containsExactly("夜枭", "夜枭（武器）");
    }

    /** 别名目标与另一页正式名冲突时，保留两条候选，不自动选择。 */
    @Test
    void keepsBothMeaningsOfAliasTargetAcrossCanonicalAndSearchNames() {
        when(warframeCommunityCatalogService.termTargets())
            .thenReturn(Map.of("alpha", List.of("Beta"), "正式名", List.of("Alpha")));
        when(warframeCommunityCatalogService.aliasTargets()).thenReturn(Map.of("玩家简称", List.of("Alpha")));
        assertThat(wikiSearch.findExactTitles("玩家简称")).containsExactly("Alpha", "Beta");
        assertThat(wikiSearch.search("玩家简称")).extracting(WarframeWikiPageDTO::pageTitle).containsExactly("Alpha",
            "Beta");
    }

    /** 两个来源独立失效，同一简称不能继承上一份目录中已删除的身份。 */
    @Test
    void resolvesOnlyVerifiedTitlesAndRefreshesEachSourceIndependently() {
        when(warframeCommunityCatalogService.termTargets()).thenReturn(Map.of("蜘蛛", List.of("Oraxia"), "profittaker",
            List.of("利润收割者圆蛛"), "刀哥", List.of("Kullervo"), "刀哥p", List.of("Kullervo Prime"), "同名",
            List.of("Alpha_B", "Alpha B", "Beta"), "测试", List.of("Special:Random", "https://example.com")));
        when(warframeCommunityCatalogService.aliasTargets()).thenReturn(Map.of());
        assertThat(wikiSearch.findExactTitles("大蜘蛛")).isEmpty();
        assertThat(wikiSearch.findExactTitles("刀哥")).containsExactly("Kullervo");
        assertThat(wikiSearch.findExactTitles("同名")).containsExactly("Alpha_B", "Beta");
        assertThat(wikiSearch.findExactTitles("测试")).isEmpty();
        when(warframeCommunityCatalogService.aliasTargets()).thenReturn(Map.of("大蜘蛛", List.of("利润收割者圆蛛")));
        assertThat(wikiSearch.findExactTitles("大蜘蛛")).containsExactly("利润收割者圆蛛");
        when(warframeCommunityCatalogService.termTargets()).thenReturn(Map.of("蜘蛛", List.of("Oraxia")));
        assertThat(wikiSearch.findExactTitles("大蜘蛛")).isEmpty();
    }
}
