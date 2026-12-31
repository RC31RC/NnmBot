package com.nnm.bot.warframe.runtime.service.market.impl;

import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemResolutionDTO;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeItemMatchSource;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeItemResolverService;
import com.nnm.bot.warframe.persistent.curated.service.reference.impl.WarframeItemResolverServiceImpl;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameIndexDTO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenWeaponService;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.WeaponNameMatch;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionWeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemMatchDTO;
import com.nnm.bot.warframe.support.DatasetCacheTestSupport;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 验证普通市场和不同拍卖目录各自的候选规则。 */
class WarframeMarketItemMatcherImplTest {
    /** 当市场目录只提供英文名称时，受管别名可用稳定 slug 解析中文查询。 */
    @Test
    void matchesChineseLegendaryCoreAliasToTheExistingEnglishMarketItem() {
        WarframeOfficialLookupService officialLookup = mock(WarframeOfficialLookupService.class);
        WarframeCommunityCatalogService communityCatalog = mock(WarframeCommunityCatalogService.class);
        WarframeItemResolverServiceImpl itemResolver = new WarframeItemResolverServiceImpl();
        WarframeMarketItemMatcherImpl itemMatcher = localMatcher();
        ReflectionTestUtils.setField(itemResolver, "warframeCommunityCatalogService", communityCatalog);
        ReflectionTestUtils.setField(itemResolver, "warframeOfficialLookupService", officialLookup);
        ReflectionTestUtils.setField(itemMatcher, "warframeOfficialLookupService", officialLookup);
        ReflectionTestUtils.setField(itemMatcher, "warframeItemResolverService", itemResolver);
        ReflectionTestUtils.setField(itemMatcher, "warframeDatasetCache", DatasetCacheTestSupport.cache());
        WarframeOfficialNameDTO legendaryCore = item("legendary_fusion_core", "Legendary Fusion Core", null);
        WarframeOfficialNameDTO ancientCore = item("ancient_fusion_core", "Ancient Fusion Core", "远古融合核心");
        when(officialLookup.nameIndex(any())).thenReturn(new WarframeOfficialNameIndexDTO(Map.of(), Map.of()));
        when(officialLookup.nameIndex(WarframeOfficialDataDomain.MARKET_ITEM))
            .thenReturn(new WarframeOfficialNameIndexDTO(
                Map.of(legendaryCore.bkey(), legendaryCore, ancientCore.bkey(), ancientCore), Map.of()));

        assertThat(itemMatcher.match("传说核心")).isEmpty();

        when(communityCatalog.aliasTargets()).thenReturn(Map.of("传说核心", List.of(legendaryCore.marketSlug())));
        assertThat(itemMatcher.match("传说核心")).singleElement().satisfies(match -> {
            assertThat(match.item()).isEqualTo(legendaryCore);
            assertThat(match.evidence().source()).isEqualTo(WarframeItemMatchSource.ALIAS);
        });
        assertThat(itemMatcher.match(legendaryCore.marketSlug())).extracting(WarframeMarketItemMatchDTO::item)
            .containsExactly(legendaryCore);
        assertThat(itemMatcher.match("远古融合核心")).extracting(WarframeMarketItemMatchDTO::item)
            .containsExactly(ancientCore);
    }

    @Test
    void expandsShortPrimeAliasAndPreservesExactSetPart() {
        WarframeMarketItemMatcherImpl matcher = localMatcher();
        WarframeOfficialLookupService lookup = mock(WarframeOfficialLookupService.class);
        WarframeCommunityCatalogService community = mock(WarframeCommunityCatalogService.class);
        WarframeItemResolverServiceImpl resolver = new WarframeItemResolverServiceImpl();
        ReflectionTestUtils.setField(resolver, "warframeCommunityCatalogService", community);
        ReflectionTestUtils.setField(resolver, "warframeOfficialLookupService", lookup);
        when(lookup.nameIndex(any())).thenReturn(new WarframeOfficialNameIndexDTO(Map.of(), Map.of()));
        ReflectionTestUtils.setField(matcher, "warframeOfficialLookupService", lookup);
        ReflectionTestUtils.setField(matcher, "warframeItemResolverService", resolver);
        ReflectionTestUtils.setField(matcher, "warframeDatasetCache", DatasetCacheTestSupport.cache());
        when(community.aliasTargets()).thenReturn(Map.of("猫甲", List.of("Khora"), "猫甲p", List.of("Khora Prime")));
        WarframeOfficialNameDTO set = item("khora_prime_set", "Khora Prime Set", "Khora Prime");
        WarframeOfficialNameDTO part = item("khora_prime_blueprint", "Khora Prime Blueprint", "Khora Prime 蓝图");
        when(lookup.nameIndex(WarframeOfficialDataDomain.MARKET_ITEM))
            .thenReturn(new WarframeOfficialNameIndexDTO(Map.of(set.bkey(), set, part.bkey(), part), Map.of()));

        assertThat(matcher.match("猫p")).extracting(WarframeMarketItemMatchDTO::item).containsExactly(set);
        assertThat(matcher.match("Khora Prime 蓝图")).extracting(WarframeMarketItemMatchDTO::item).containsExactly(part);
        assertThat(matcher.match("khora_prime_set")).extracting(WarframeMarketItemMatchDTO::item).containsExactly(set);
    }

    @Test
    void shortFragmentsPreferSetsAndKeepAmbiguousSetMatches() {
        WarframeMarketItemMatcherImpl matcher = localMatcher();
        WarframeOfficialLookupService lookup = mock(WarframeOfficialLookupService.class);
        ReflectionTestUtils.setField(matcher, "warframeOfficialLookupService", lookup);
        WarframeItemResolverService resolver = mock(WarframeItemResolverService.class);
        ReflectionTestUtils.setField(matcher, "warframeItemResolverService", resolver);
        when(resolver.resolvePublicName(any())).thenReturn(WarframeItemResolutionDTO.notFound());
        ReflectionTestUtils.setField(matcher, "warframeDatasetCache", DatasetCacheTestSupport.cache());
        WarframeOfficialNameDTO guandao = item("guandao_prime_set", "Guandao Prime Set", "关刀 Prime");
        WarframeOfficialNameDTO blade = item("guandao_prime_blade", "Guandao Prime Blade", "关刀 Prime 刀刃");
        WarframeOfficialNameDTO critical = item("critical_delay", "Critical Delay", "关键延迟");
        WarframeOfficialNameDTO sevagoth = item("sevagoth_prime_set", "Sevagoth Prime Set", "Sevagoth Prime");
        WarframeOfficialNameDTO blueprint =
            item("sevagoth_prime_blueprint", "Sevagoth Prime Blueprint", "Sevagoth Prime 蓝图");
        WarframeOfficialNameDTO gara = item("gara_prime_set", "Gara Prime Set", "Gara Prime");
        WarframeOfficialNameDTO gauss = item("gauss_prime_set", "Gauss Prime Set", "Gauss Prime");
        WarframeOfficialNameDTO frost = item("frost_prime_chassis", "Frost Prime Chassis", "Frost Prime 机体");
        WarframeOfficialNameDTO normal = item("synth_chassis", "Synth Chassis", "合成机体");
        List<WarframeOfficialNameDTO> catalog =
            List.of(guandao, blade, critical, sevagoth, blueprint, gara, gauss, frost, normal);
        when(lookup.nameIndex(WarframeOfficialDataDomain.MARKET_ITEM)).thenReturn(new WarframeOfficialNameIndexDTO(
            catalog.stream().collect(Collectors.toMap(WarframeOfficialNameDTO::bkey, row -> row)), Map.of()));

        assertThat(matcher.match("关")).extracting(WarframeMarketItemMatchDTO::item).containsExactly(guandao);
        assertThat(matcher.match("goth")).extracting(WarframeMarketItemMatchDTO::item).containsExactly(sevagoth);
        assertThat(matcher.match("svgt")).extracting(WarframeMarketItemMatchDTO::item).containsExactly(sevagoth);
        assertThat(matcher.match("Sevagoth Prime 蓝图")).extracting(WarframeMarketItemMatchDTO::item)
            .containsExactly(blueprint);
        assertThat(matcher.match("chassis")).extracting(WarframeMarketItemMatchDTO::item).containsExactly(frost);
        assertThat(matcher.match("Synth Chassis")).extracting(WarframeMarketItemMatchDTO::item).containsExactly(normal);
        assertThat(matcher.match("ga")).extracting(WarframeMarketItemMatchDTO::item).containsExactly(gara, gauss);
        assertThat(matcher.match("q")).isEmpty();
        // 缺少对应的 Prime 商品时，不能将唯一前缀命中的普通商品当作查询目标。
        assertThat(matcher.match("Synth Prime")).isEmpty();
        assertThat(matcher.match("合成 Prime")).isEmpty();
    }

    @Test
    void rivenPrefersTheTypedExactNameAndSortsFragmentCandidatesBySlug() {
        WarframeMarketWeaponMatcherImpl matcher = new WarframeMarketWeaponMatcherImpl();
        ReflectionTestUtils.setField(matcher, "warframeRivenWeaponService", mock(WarframeRivenWeaponService.class));
        WarframeItemResolverServiceImpl resolver = mock(WarframeItemResolverServiceImpl.class);
        ReflectionTestUtils.setField(matcher, "warframeItemResolverService", resolver);
        when(resolver.resolvePublicName(any())).thenReturn(WarframeItemResolutionDTO.notFound());
        WarframeMarketAuctionWeaponDTO base = weapon("latron", "Latron", "拉特昂");
        WarframeMarketAuctionWeaponDTO prime = weapon("latron_prime", "Latron Prime", "拉特昂 Prime");
        List<WarframeMarketAuctionWeaponDTO> catalog = List.of(prime, base);
        when(resolver.auctionWeaponSearchTerms("拉特昂")).thenReturn(List.of("Latron Prime"));
        when(resolver.auctionWeaponSearchTerms("拉特P")).thenReturn(List.of("Latron Prime"));

        assertThat(matcher.match("拉特昂", catalog, WeaponNameMatch.FRAGMENT)).containsExactly(base);
        assertThat(matcher.match("拉特P", catalog, WeaponNameMatch.RIVEN_EXACT)).containsExactly(prime);
        assertThat(matcher.match("拉特", catalog, WeaponNameMatch.FRAGMENT)).containsExactly(base, prime);
        assertThat(matcher.match("啦特昂", catalog, WeaponNameMatch.FRAGMENT)).isEmpty();
    }

    @Test
    void correctsChineseTyposOnlyAfterExactAliasesAndFragments() {
        WarframeMarketWeaponMatcherImpl matcher = new WarframeMarketWeaponMatcherImpl();
        ReflectionTestUtils.setField(matcher, "warframeRivenWeaponService", mock(WarframeRivenWeaponService.class));
        WarframeItemResolverService resolver = mock(WarframeItemResolverService.class);
        ReflectionTestUtils.setField(matcher, "warframeItemResolverService", resolver);
        when(resolver.resolvePublicName(any())).thenReturn(WarframeItemResolutionDTO.notFound());
        WarframeMarketAuctionWeaponDTO latron = weapon("latron", "Latron", "拉特昂");
        WarframeMarketAuctionWeaponDTO amanata = weapon("amanata", "Amanata", "天薙刀");
        WarframeMarketAuctionWeaponDTO alternate = weapon("similar", "Similar", "天魁刀");
        List<WarframeMarketAuctionWeaponDTO> catalog = List.of(alternate, latron, amanata);
        assertThat(matcher.match("啦特昂", catalog, WeaponNameMatch.TYPO)).containsExactly(latron);
        assertThat(matcher.match("天梯刀", catalog, WeaponNameMatch.TYPO)).containsExactly(amanata);
        assertThat(matcher.match("墳薙刀", catalog, WeaponNameMatch.TYPO)).containsExactly(amanata);
        assertThat(matcher.match("天梯刀", catalog, WeaponNameMatch.RIVEN_EXACT)).isEmpty();
        when(resolver.auctionWeaponSearchTerms("天梯刀")).thenReturn(List.of("Similar"));
        assertThat(matcher.match("天梯刀", catalog, WeaponNameMatch.TYPO)).containsExactly(alternate);
    }

    /** 变体词不能凭空拼接。只有当前官方目录确实存在亲子关系时才可组合。 */
    @Test
    void checksVariantOfCorrectedAliasAgainstOfficialParent() {
        WarframeCommunityCatalogService community = mock(WarframeCommunityCatalogService.class);
        WarframeOfficialLookupService lookup = mock(WarframeOfficialLookupService.class);
        WarframeItemResolverServiceImpl resolver = new WarframeItemResolverServiceImpl();
        ReflectionTestUtils.setField(resolver, "warframeCommunityCatalogService", community);
        ReflectionTestUtils.setField(resolver, "warframeOfficialLookupService", lookup);
        when(community.aliasTargets()).thenReturn(Map.of("波波枪", List.of("Nukor")));
        WarframeOfficialNameDTO base =
            new WarframeOfficialNameDTO(1L, "/Nukor", "WEAPON", "Nukor", "努寇微波枪", null, null, null, null);
        WarframeOfficialNameDTO variant = new WarframeOfficialNameDTO(2L, "/KuvaNukor", "WEAPON", "Kuva Nukor",
            "赤毒·努寇微波枪", "/Nukor", null, null, null);
        when(lookup.nameIndex(WarframeOfficialDataDomain.WEAPON))
            .thenReturn(new WarframeOfficialNameIndexDTO(Map.of(base.bkey(), base, variant.bkey(), variant),
                Map.of("nukor", List.of(base.bkey()), "赤毒努寇微波枪", List.of(variant.bkey()))));
        assertThat(resolver.suggestAliasNames("波波枪")).isEmpty();
        assertThat(resolver.suggestAliasNames("波波抢")).containsExactly("波波枪");
        assertThat(resolver.suggestAliasNames("赤毒波波抢")).containsExactly("赤毒波波枪");
        assertThat(resolver.suggestAliasNames("波波抢赤毒")).containsExactly("波波枪赤毒");
        assertThat(resolver.suggestAliasNames("普通波波抢")).isEmpty();
        when(lookup.nameIndex(WarframeOfficialDataDomain.WEAPON))
            .thenReturn(new WarframeOfficialNameIndexDTO(Map.of(), Map.of()));
        assertThat(resolver.suggestAliasNames("赤毒波波抢")).isEmpty();
    }

    /** 默认使用受管商品目录。 */
    private static WarframeMarketItemMatcherImpl localMatcher() {
        WarframeMarketItemMatcherImpl matcher = new WarframeMarketItemMatcherImpl();
        return matcher;
    }

    private static WarframeOfficialNameDTO item(String slug, String english, String chinese) {
        return new WarframeOfficialNameDTO(1L, slug, WarframeOfficialDataDomain.MARKET_ITEM.domainCode(), english,
            chinese, null, null, null, slug);
    }

    private static WarframeMarketAuctionWeaponDTO weapon(String slug, String english, String chinese) {
        return new WarframeMarketAuctionWeaponDTO(slug, "", english, chinese);
    }
}
