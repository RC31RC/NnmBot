package com.nnm.bot.warframe.plugin.runtime.market;

import com.nnm.bot.core.plugin.api.CommandInput;

import com.fasterxml.jackson.databind.JsonNode;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.api.RelatedCommand;
import java.io.InputStream;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.common.response.PageResult;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.warframe.plugin.CommandReplyTestData;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeMarketAuctionVO;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketAuctionQuery;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionPageDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionInputDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionWeaponDTO;
import com.nnm.bot.warframe.runtime.service.market.impl.WarframeRivenAuctionInputServiceImpl;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenAuctionReviewService;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeRivenAuctionParseDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeRivenAuctionParseDTO.AmbiguousWeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeRivenAuctionParseDTO.ResolvedDTO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketService;
import com.nnm.bot.warframe.runtime.service.market.impl.WarframeMarketWeaponMatcherImpl;
import com.nnm.bot.warframe.plugin.runtime.riven.RivenPriceTrendPlugin;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenPriceTrendVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenPriceTrendVO.HistoryVO;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenPriceHistoryService;
import com.nnm.bot.warframe.plugin.runtime.market.WarframePriceTrendChart.ChartedVO;
import com.nnm.bot.warframe.runtime.service.riven.impl.WarframeRivenPriceTrendServiceImpl;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeItemResolverService;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityRecordDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenAttributeDTO;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenAttributeService;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import java.util.Set;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenFamilyDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenWeaponDTO;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenWeaponService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MarketRivenPluginTest {
    private final MarketRivenPlugin plugin = new MarketRivenPlugin();
    private final WarframeMarketService service = mock(WarframeMarketService.class);
    private final WarframeItemResolverService resolver = mock(WarframeItemResolverService.class);
    private final WarframeMarketWeaponMatcherImpl matcher = new WarframeMarketWeaponMatcherImpl();
    private final WarframeRivenAuctionInputServiceImpl rivenAuctionInputService = new WarframeRivenAuctionInputServiceImpl();
    private final WarframeCommunityCatalogService community = mock(WarframeCommunityCatalogService.class);
    private final WarframeRivenAttributeService definitions = mock(WarframeRivenAttributeService.class);

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(plugin, "marketService", service);
        ReflectionTestUtils.setField(matcher, "itemResolver", resolver);
        ReflectionTestUtils.setField(plugin, "rivenAuctionInputService", rivenAuctionInputService);
        ReflectionTestUtils.setField(rivenAuctionInputService, "weaponMatcher", matcher);
        ReflectionTestUtils.setField(rivenAuctionInputService, "warframeCommunityCatalogService", community);
        ReflectionTestUtils.setField(rivenAuctionInputService, "officialAttributes", definitions);
        ReflectionTestUtils.setField(plugin, "officialLookup", mock(WarframeOfficialLookupService.class));
        ReflectionTestUtils.setField(plugin, "rivenAuctionReviewService", mock(WarframeRivenAuctionReviewService.class));
        when(definitions.definitions())
            .thenReturn(List.of(definition("multishot", false), definition("critical_chance", false),
                definition("critical_damage", false), definition("base_damage_/_melee_damage", false),
                definition("critical_chance_on_slide_attack", false), definition("recoil", false)));
        when(community.rivenAliases()).thenReturn(List.of(attribute("多重", "multishot"),
            attribute("暴击", "critical_chance"), attribute("爆伤", "critical_damage"),
            attribute("基双爆", "base_damage_/_melee_damage,critical_chance,critical_damage"),
            attribute("多双爆", "multishot,critical_chance,critical_damage"),
            attribute("划爆", "critical_chance_on_slide_attack"), attribute("后坐力", "recoil")));
        when(service.queryAuctions(any())).thenAnswer(invocation -> {
            WarframeMarketAuctionQuery query = invocation.getArgument(0);
            return Optional.of(new WarframeMarketAuctionPageDTO(query.type(), query.weaponName(), query.weaponSlug(),
                query.positiveStats(), query.negativeStats(), PageResult.of(List.of(), query.page(), 10, 0),
                query.requireNegative()));
        });
    }

    @Test
    void matchesAWeaponFragmentWithoutConsumingAttributesOrPage() throws Exception {
        when(service.fetchAuctionWeapons("riven"))
            .thenReturn(List.of(item("nukor", "Nukor", "努寇微波枪"), item("okina", "Okina", "翁")));
        runCommand(invocation("微波 多重 负后坐力 2"));

        WarframeMarketAuctionQuery query = captureQuery();
        assertThat(query.weaponSlug()).isEqualTo("nukor");
        assertThat(query.positiveStats()).containsExactly("multishot");
        assertThat(query.negativeStats()).containsExactly("recoil");
        assertThat(query.page()).isEqualTo(2);
    }

    @Test
    void ambiguousFragmentsReturnCandidatesInSlugOrder() throws Exception {
        when(service.fetchAuctionWeapons("riven"))
            .thenReturn(List.of(item("sample", "Sample", "努倭微波枪"), item("nukor", "Nukor", "努寇微波枪")));

        CommandResult result = runCommand(invocation("微波枪"));

        assertThat(CommandReplyTestData.text(result)).contains("努寇微波枪、努倭微波枪");
        verify(service, never()).queryAuctions(any());
    }

    @Test
    void correctsWeaponTypoAndKeepsMultiwordAttributeNegativeAndPage() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("nukor", "Nukor", "努寇微波枪")));
        when(community.rivenAliases()).thenReturn(List.of(attribute("多 重", "multishot"), attribute("后坐力", "recoil")));

        assertThat(runCommand(invocation("努倭寇微波枪 多 重 负 后坐力 2")).successful()).isTrue();
        WarframeMarketAuctionQuery query = captureQuery();
        assertThat(query.weaponSlug()).isEqualTo("nukor");
        assertThat(query.positiveStats()).containsExactly("multishot");
        assertThat(query.negativeStats()).containsExactly("recoil");
        assertThat(query.page()).isEqualTo(2);
    }

    @Test
    void parsesCorrectedWeaponAndStatsBeforeAnyOrderQuery() throws Exception {
        WarframeMarketAuctionWeaponDTO weapon = item("nukor", "Nukor", "努寇微波枪");
        when(community.rivenAliases()).thenReturn(List.of(attribute("多 重", "multishot"),
            attribute("爆伤", "critical_damage"), attribute("后坐力", "recoil")));
        CommandInvocation invocation = invocation("努倭寇微波枪 多 重 爆伤 负 后坐力 3");

        assertThat(plugin.parse(invocation).page()).isEqualTo(3);
        WarframeRivenAuctionParseDTO parsed = rivenAuctionInputService.parse(plugin.parse(invocation).tokens(),
            List.of(weapon));

        assertThat(parsed).isInstanceOfSatisfying(ResolvedDTO.class, criteria -> {
            assertThat(criteria.weapon()).isEqualTo(weapon);
            assertThat(criteria.positiveStats()).containsExactly("multishot", "critical_damage");
            assertThat(criteria.negativeStats()).containsExactly("recoil");
            assertThat(criteria.requireNegative()).isFalse();
        });
        verifyNoInteractions(service);
    }

    @Test
    void acceptsStatsAndPageBeforeTheWeapon() throws Exception {
        WarframeMarketAuctionWeaponDTO weapon = item("nukor", "Nukor", "努寇微波枪");
        WarframeMarketAuctionInputDTO input = plugin.parse(invocation("多重 3 负后坐力 努寇微波枪"));
        assertThat(input.page()).isEqualTo(3);
        WarframeRivenAuctionParseDTO parsed = rivenAuctionInputService.parse(input.tokens(), List.of(weapon));
        assertThat(parsed).isInstanceOfSatisfying(ResolvedDTO.class, criteria -> {
            assertThat(criteria.weapon()).isEqualTo(weapon);
            assertThat(criteria.positiveStats()).containsExactly("multishot");
            assertThat(criteria.negativeStats()).containsExactly("recoil");
        });
    }

    @Test
    void returnsAmbiguousWeaponsInMatcherOrderWithoutResolvingAttributes() throws Exception {
        WarframeMarketAuctionWeaponDTO firstWeapon = item("nukor", "Nukor", "努寇微波枪");
        WarframeMarketAuctionWeaponDTO secondWeapon = item("sample", "Sample", "努倭微波枪");

        WarframeRivenAuctionParseDTO parsed =
            rivenAuctionInputService.parse(List.of("微波枪", "多重"), List.of(secondWeapon, firstWeapon));

        assertThat(parsed).isEqualTo(new AmbiguousWeaponDTO(List.of(firstWeapon, secondWeapon)));
        verifyNoInteractions(definitions, community, service);
    }

    @Test
    void equallyLikelyTyposKeepBothCandidatesInSlugOrder() throws Exception {
        when(service.fetchAuctionWeapons("riven"))
            .thenReturn(List.of(item("sample", "Sample", "努倭微波枪"), item("nukor", "Nukor", "努寇微波枪")));

        CommandResult result = runCommand(invocation("努倭寇微波枪 多重 负任意 3"));

        assertThat(CommandReplyTestData.text(result)).contains("努寇微波枪、努倭微波枪");
        verify(service, never()).queryAuctions(any());
    }

    @Test
    void auctionsAndTrendResolveOkinaThroughTheSameCatalog() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("okina", "Okina", "翁")));
        when(resolver.auctionWeaponSearchTerms("翁")).thenReturn(List.of("Okina", "Okina Prime"));
        CommandResult auction = runCommand(invocation("翁"));
        assertThat(captureQuery().weaponSlug()).isEqualTo("okina");

        WarframeRivenPriceTrendServiceImpl prices = new WarframeRivenPriceTrendServiceImpl();
        ReflectionTestUtils.setField(prices, "weaponMatcher", matcher);
        WarframeRivenWeaponService catalog = mock(WarframeRivenWeaponService.class);
        WarframeRivenWeaponDTO okina = new WarframeRivenWeaponDTO("/okina", "翁", "Okina", null);
        when(catalog.families())
            .thenReturn(List.of(new WarframeRivenFamilyDTO(okina, List.of(okina), "okina", "melee", null)));
        ReflectionTestUtils.setField(prices, "weaponCatalog", catalog);
        WarframeRivenPriceHistoryService history = mock(WarframeRivenPriceHistoryService.class);
        when(history.find("okina")).thenReturn(new HistoryVO("pc", 0, 0, null, null, null, null, List.of(), false));
        ReflectionTestUtils.setField(prices, "warframeRivenPriceHistoryService", history);
        RivenPriceTrendPlugin trend = new RivenPriceTrendPlugin();
        ReflectionTestUtils.setField(trend, "trendService", prices);

        String linkedSlug = links(auction).getLast().arguments().getFirst().value();
        for (String input : List.of("翁", linkedSlug)) {
            CommandInvocation invocation =
                new CommandInvocation(mock(BotMessageContext.class), "riven-price-trend", "走势", input);
            CommandResult result = trend.handle(invocation, trend.parse(invocation));
            assertThat(CommandReplyTestData.data(result)).isInstanceOfSatisfying(ChartedVO.class,
                view -> assertThat(view.data()).isInstanceOfSatisfying(WarframeRivenPriceTrendVO.class, data -> {
                    assertThat(data.marketSlug()).isEqualTo("okina");
                    assertThat(data.weaponName()).isEqualTo("翁");
                    assertThat(data.history().points()).isEmpty();
                    assertThat(data.history().platform()).isEqualTo("pc");
                }));
        }
        verify(service).fetchAuctionWeapons("riven");
        verify(service, never()).fetchStatistics(anyString());
    }

    @Test
    void actualUpstreamAliasesRequireLocalCriticalChanceAlias() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        ArrayList<WarframeRivenAttributeDTO> attributes = new ArrayList<>();
        try (InputStream stream = getClass().getResourceAsStream("/warframe/market_riven_tion.json")) {
            for (JsonNode node : mapper.readTree(stream))
                attributes.add(definition(node.path("url_name").asText(), node.path("effect").asText(),
                    node.path("search_only").asBoolean()));
        }
        ArrayList<WarframeCommunityRecordDTO<WarframeCommunityRecordDTO.RivenAliasDTO>> aliases =
            new ArrayList<WarframeCommunityRecordDTO<WarframeCommunityRecordDTO.RivenAliasDTO>>();
        try (InputStream stream = getClass().getResourceAsStream("/warframe/market_riven_tion_alias.json")) {
            for (JsonNode node : mapper.readTree(stream))
                aliases.add(attribute(node.path("cn").asText(), node.path("en").asText()));
        }
        assertThat(aliases).noneMatch(record -> record.details().aliasName().equals("暴击"));
        when(definitions.definitions()).thenReturn(attributes);
        when(community.rivenAliases()).thenReturn(aliases);
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("latron", "Latron")));
        when(resolver.auctionWeaponSearchTerms("拉特昂")).thenReturn(List.of("Latron"));
        assertThat(CommandReplyTestData.text(runCommand(invocation("拉特昂 多重 暴击 爆伤 负任意")))).contains("无法识别词条")
            .contains("暴击");
        verify(service, never()).queryAuctions(any());

        aliases.add(attribute("暴击", "critical_chance"));
        runCommand(invocation("拉特昂 多重 暴击 爆伤 负任意"));
        WarframeMarketAuctionQuery query = captureQuery();
        assertThat(query.positiveStats()).containsExactly("critical_chance", "critical_damage", "multishot");
        assertThat(query.requireNegative()).isTrue();
    }

    @Test
    void preservesMultiwordWeaponAndParsesAttributesAndPage() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("dual_toxocyst", "Dual Toxocyst")));

        CommandResult result = runCommand(invocation("Dual Toxocyst 暴击 负后坐力 2"));

        WarframeMarketAuctionQuery query = captureQuery();
        assertThat(query.weaponSlug()).isEqualTo("dual_toxocyst");
        assertThat(query.positiveStats()).containsExactly("critical_chance");
        assertThat(query.negativeStats()).containsExactly("recoil");
        assertThat(query.page()).isEqualTo(2);
        assertThat(CommandReplyTestData.data(result)).isInstanceOf(WarframeMarketAuctionVO.class);
    }

    @Test
    void combinesOneHtmlPayloadWithSummaryAndSingleNavigationBlock() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("latron", "Latron")));
        doAnswer(invocation -> {
            WarframeMarketAuctionQuery query = invocation.getArgument(0);
            return Optional.of(new WarframeMarketAuctionPageDTO(query.type(), query.weaponName(), query.weaponSlug(),
                query.positiveStats(), query.negativeStats(), PageResult.of(List.of(), query.page(), 10, 60),
                query.requireNegative()));
        }).when(service).queryAuctions(any());

        CommandResult result = runCommand(invocation("latron 暴击 2"));

        assertThat(result.blocks()).hasSize(3);
        assertThat(result.blocks().getFirst()).isInstanceOf(ReplyBlock.HtmlData.class);
        assertThat(result.blocks().get(1)).isInstanceOf(ReplyBlock.Markdown.class);
        assertThat(result.blocks().getLast()).isInstanceOf(ReplyBlock.Navigation.class);
        List<RelatedCommand> commands = links(result);
        assertThat(commands).extracting(RelatedCommand::title).containsExactly("上一页（第 1 页）", "第 3 页", "第 4 页", "第 5 页",
            "紫卡价格走势");
        assertThat(commands).extracting(link -> link.arguments().getFirst().value()).containsExactly(
            "latron critical_chance 1", "latron critical_chance 3", "latron critical_chance 4",
            "latron critical_chance 5", "latron");
        assertThat(commands.getLast().targetCode()).isEqualTo("riven-price-trend");
    }

    @Test
    void parsesMultiwordEffectsAndAliasesAfterPrimeWeapon() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("reaper_prime", "Reaper Prime")));
        when(definitions.definitions()).thenReturn(List.of(definition("critical_chance", "Critical Chance"),
            definition("critical_damage", "Critical Damage"), definition("recoil", "Weapon Recoil")));
        when(community.rivenAliases())
            .thenReturn(List.of(attribute("Double Critical", "critical_chance,critical_damage")));

        runCommand(invocation("Reaper Prime Double Critical 负Weapon Recoil 2"));

        WarframeMarketAuctionQuery query = captureQuery();
        assertThat(query.weaponSlug()).isEqualTo("reaper_prime");
        assertThat(query.positiveStats()).containsExactly("critical_chance", "critical_damage");
        assertThat(query.negativeStats()).containsExactly("recoil");
        assertThat(query.page()).isEqualTo(2);
    }

    @Test
    void negativeMarkerDoesNotLeakIntoFollowingMultiwordPositive() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("latron", "Latron")));
        when(definitions.definitions()).thenReturn(List.of(definition("critical_chance", "Critical Chance"),
            definition("critical_damage", "Critical Damage")));

        runCommand(invocation("latron 负 Critical Chance Critical Damage"));

        WarframeMarketAuctionQuery query = captureQuery();
        assertThat(query.negativeStats()).containsExactly("critical_chance");
        assertThat(query.positiveStats()).containsExactly("critical_damage");
    }

    @Test
    void longestMultiwordEffectWinsOverShorterAlias() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("latron", "Latron")));
        when(definitions.definitions()).thenReturn(List.of(definition("critical_chance", "Critical Chance"),
            definition("critical_damage", "Critical Damage")));
        when(community.rivenAliases()).thenReturn(List.of(attribute("Critical", "critical_damage")));

        runCommand(invocation("latron Critical Chance"));

        assertThat(captureQuery().positiveStats()).containsExactly("critical_chance");
    }

    @Test
    void multiwordEffectsCanEndWithJoinedChineseStat() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("latron", "Latron")));
        when(definitions.definitions()).thenReturn(
            List.of(definition("critical_chance", "Critical Chance"), definition("multishot", "Multishot")));

        runCommand(invocation("latron Critical Chance多重 负任意"));

        WarframeMarketAuctionQuery query = captureQuery();
        assertThat(query.positiveStats()).containsExactly("critical_chance", "multishot");
        assertThat(query.requireNegative()).isTrue();
    }

    @Test
    void ambiguousMultiwordAliasIsNotResolvedByShorterPrefix() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("latron", "Latron")));
        when(definitions.definitions()).thenReturn(List.of(definition("critical_chance", "Critical Chance"),
            definition("critical_damage", "Critical Damage")));
        when(community.rivenAliases()).thenReturn(
            List.of(attribute("Critical", "critical_damage"), attribute("Critical Chance", "critical_damage")));

        assertThat(CommandReplyTestData.text(runCommand(invocation("latron Critical Chance")))).contains("词条存在多个候选");
        verify(service, never()).queryAuctions(any());
    }

    @Test
    void multiwordConditionsStillRejectDuplicatesLimitsAndUnrecognizedRemainders() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("latron", "Latron")));
        when(definitions.definitions()).thenReturn(
            List.of(definition("critical_chance", "Critical Chance"), definition("critical_damage", "Critical Damage"),
                definition("multishot", "Multishot"), definition("recoil", "Weapon Recoil")));

        for (String condition : List.of("Critical Chance Critical Chance", "Critical Chance 负Critical Chance",
            "负Critical Chance 负Weapon Recoil", "Critical Chance Critical Damage Multishot Weapon Recoil")) {
            assertThat(CommandReplyTestData.text(runCommand(invocation("latron " + condition)))).as(condition)
                .contains("最多指定三个不同正面词条和一个负面词条");
        }
        for (String condition : List.of("Critical", "Critical Chance unknown", "负面", "负 负任意")) {
            assertThat(CommandReplyTestData.text(runCommand(invocation("latron " + condition)))).as(condition)
                .isNotBlank();
        }
        verify(service, never()).queryAuctions(any());
    }

    @Test
    void negativeBoundaryCannotBeConsumedByMultiwordAlias() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("latron", "Latron")));
        when(community.rivenAliases()).thenReturn(
            List.of(attribute("多重 负后坐力", "critical_chance"), attribute("多重", "multishot"), attribute("后坐力", "recoil")));

        runCommand(invocation("latron 多重 负后坐力"));

        WarframeMarketAuctionQuery query = captureQuery();
        assertThat(query.positiveStats()).containsExactly("multishot");
        assertThat(query.negativeStats()).containsExactly("recoil");
    }

    @Test
    void communityTranslationResolvesAgainstRivenCatalogNotMarketSet() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("latron", "Latron")));
        when(resolver.auctionWeaponSearchTerms("拉特昂")).thenReturn(List.of("Latron"));

        runCommand(invocation("拉特昂"));

        assertThat(captureQuery().weaponSlug()).isEqualTo("latron");
        verify(service, never()).fetchItems();
        verify(resolver, never()).resolve(anyString());
    }

    @Test
    void anyNegativeIsPassedAsARealFilter() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("latron", "Latron")));

        runCommand(invocation("latron 负任意"));

        assertThat(captureQuery().requireNegative()).isTrue();
    }

    @Test
    void parsesCompleteChineseWeaponAndThreePositiveStatsWithAnyNegative() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("latron", "Latron")));
        when(resolver.auctionWeaponSearchTerms("拉特昂")).thenReturn(List.of("Latron"));

        runCommand(invocation("拉特昂 多重 暴击 爆伤 负任意"));

        WarframeMarketAuctionQuery query = captureQuery();
        assertThat(query.weaponSlug()).isEqualTo("latron");
        assertThat(query.positiveStats()).containsExactly("critical_chance", "critical_damage", "multishot");
        assertThat(query.negativeStats()).isEmpty();
        assertThat(query.requireNegative()).isTrue();
    }

    @Test
    void parsesCompoundPositiveAndNegativeStatsWithoutExtendingWeaponName() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("reaper_prime", "Reaper Prime")));
        when(resolver.auctionWeaponSearchTerms("收割者 Prime")).thenReturn(List.of("Reaper Prime"));

        runCommand(invocation("收割者 Prime 基双爆 负划爆"));

        WarframeMarketAuctionQuery query = captureQuery();
        assertThat(query.weaponSlug()).isEqualTo("reaper_prime");
        assertThat(query.positiveStats()).containsExactly("base_damage_/_melee_damage", "critical_chance",
            "critical_damage");
        assertThat(query.negativeStats()).containsExactly("critical_chance_on_slide_attack");
    }

    @Test
    void parsesBaseDamageCompoundAlias() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("orthos_prime", "Orthos Prime")));

        runCommand(invocation("Orthos Prime 基双爆"));

        assertThat(captureQuery().positiveStats()).containsExactly("base_damage_/_melee_damage", "critical_chance",
            "critical_damage");
    }

    @Test
    void parsesConfiguredMultishotCompound() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("latron", "Latron")));
        runCommand(invocation("latron 多双爆 负任意"));
        assertThat(captureQuery().positiveStats()).containsExactly("critical_chance", "critical_damage", "multishot");
    }

    @Test
    void compoundAliasIsNotHardcoded() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("latron", "Latron")));
        when(community.rivenAliases()).thenReturn(List.of(attribute("多重", "multishot")));
        assertThat(CommandReplyTestData.text(runCommand(invocation("latron 多双爆")))).contains("无法识别词条");
        verify(service, never()).queryAuctions(any());
    }

    @Test
    void handlesJoinedAttributesAndRejectsInvalidCombinations() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("latron", "Latron")));
        runCommand(invocation("latron 多重暴击爆伤 负任意"));
        assertThat(captureQuery().positiveStats()).containsExactly("critical_chance", "critical_damage", "multishot");
        clearInvocations(service);
        for (String conditions : List.of("多重 多重", "多重 负多重", "负多双爆", "基双爆 多重", "负")) {
            assertThat(CommandReplyTestData.text(runCommand(invocation("latron " + conditions)))).isNotBlank();
        }
        verify(service, never()).queryAuctions(any());
    }

    @Test
    void unknownWeaponOrAttributeNeverReachesAuctionApi() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("latron", "Latron")));

        assertThat(CommandReplyTestData.text(runCommand(invocation("latron 错误词条")))).contains("检查");
        verify(service, never()).queryAuctions(any());
    }

    @Test
    void unavailableCatalogDoesNotSendGuessedSlug() {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of());

        assertThat(CommandReplyTestData.text(runCommand(invocation("latron")))).contains("暂时无法获取拍卖武器目录");
        verify(service, never()).queryAuctions(any());
    }

    @Test
    void ambiguousAttributeRequiresClarification() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("latron", "Latron")));
        when(community.rivenAliases())
            .thenReturn(List.of(attribute("暴击", "critical_chance"), attribute("暴击", "critical_damage")));

        assertThat(CommandReplyTestData.text(runCommand(invocation("latron 暴击")))).contains("词条存在多个候选");
        verify(service, never()).queryAuctions(any());
    }

    @Test
    void rejectsUnknownSearchOnlyAndPlaceholderCodesEvenThroughAliases() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("latron", "Latron")));
        when(definitions.definitions()).thenReturn(List.of(definition("critical_chance", false),
            definition("search_stat", true), definition("has", false), definition("none", false)));
        when(community.rivenAliases()).thenReturn(List.of(attribute("未知", "unknown"),
            attribute("错误组合", "critical_chance,unknown"), attribute("仅搜索", "search_stat"), attribute("有占位", "has"),
            attribute("无占位", "none"), attribute("搜索组合", "critical_chance,search_stat")));

        for (String condition : List.of("未知", "错误组合", "仅搜索", "有占位", "无占位", "搜索组合", "unknown", "search_stat", "has",
            "none")) {
            assertThat(CommandReplyTestData.text(runCommand(invocation("latron " + condition)))).as(condition)
                .contains("无法识别词条");
        }
        verify(service, never()).queryAuctions(any());
    }

    @Test
    void aliasCannotSupplyDefinitionWhenFormalCatalogIsEmpty() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("latron", "Latron")));
        when(definitions.definitions()).thenReturn(List.of());

        assertThat(CommandReplyTestData.text(runCommand(invocation("latron 多重")))).contains("无法识别词条");
        verify(service, never()).queryAuctions(any());
    }

    @Test
    void compoundOrderDoesNotCreateFalseAmbiguity() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("latron", "Latron")));
        when(community.rivenAliases()).thenReturn(List.of(attribute("双爆", "critical_chance,critical_damage"),
            attribute("双爆", "critical_damage,critical_chance")));

        runCommand(invocation("latron 双爆"));

        assertThat(captureQuery().positiveStats()).containsExactly("critical_chance", "critical_damage");
    }

    private static WarframeRivenAttributeDTO definition(String code, boolean searchOnly) {
        return definition(code, code, searchOnly);
    }

    private static WarframeRivenAttributeDTO definition(String code, String effect) {
        return definition(code, effect, false);
    }

    private static WarframeRivenAttributeDTO definition(String code, String effect, boolean searchOnly) {
        return new WarframeRivenAttributeDTO(code, effect, effect, "default", false, false, null, searchOnly, null, "%",
            Set.of(), List.of());
    }

    private WarframeMarketAuctionQuery captureQuery() {
        ArgumentCaptor<WarframeMarketAuctionQuery> captor = ArgumentCaptor.forClass(WarframeMarketAuctionQuery.class);
        verify(service).queryAuctions(captor.capture());
        return captor.getValue();
    }

    private static CommandInvocation invocation(String input) {
        return new CommandInvocation(mock(BotMessageContext.class), "market-riven", "zk", input);
    }

    private static WarframeCommunityRecordDTO<WarframeCommunityRecordDTO.RivenAliasDTO> attribute(String name,
        String code) {
        return new WarframeCommunityRecordDTO<>(1L, name, new WarframeCommunityRecordDTO.RivenAliasDTO(code, name));
    }

    private static WarframeMarketAuctionWeaponDTO item(String slug, String name) throws Exception {
        return item(slug, name, name);
    }

    private static WarframeMarketAuctionWeaponDTO item(String slug, String name, String chineseName) throws Exception {
        return new WarframeMarketAuctionWeaponDTO(slug, "", name, chineseName);
    }

    private CommandResult runCommand(CommandInvocation invocation) {
        return plugin.handle(invocation, plugin.parse(invocation));
    }

    private static List<RelatedCommand> links(CommandResult result) {
        return result.blocks().stream().filter(ReplyBlock.Navigation.class::isInstance)
            .map(ReplyBlock.Navigation.class::cast).flatMap(block -> block.commands().stream()).toList();
    }
}
