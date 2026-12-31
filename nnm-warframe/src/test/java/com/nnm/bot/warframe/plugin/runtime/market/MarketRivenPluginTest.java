package com.nnm.bot.warframe.plugin.runtime.market;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemResolutionDTO;
import com.nnm.bot.common.response.PageResult;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.warframe.runtime.service.market.impl.WarframeMarketItemMatcherImpl;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameIndexDTO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.messaging.model.RelatedCommand;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityRecordDTO;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeItemResolverService;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenAttributeDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenFamilyDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenWeaponDTO;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenAttributeService;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenWeaponService;
import com.nnm.bot.warframe.plugin.CommandReplyTestData;
import com.nnm.bot.warframe.plugin.runtime.market.WarframePriceTrendChart.ChartedVO;
import com.nnm.bot.warframe.plugin.runtime.riven.RivenPriceTrendPlugin;
import com.nnm.bot.warframe.runtime.mapper.market.WarframeCurrencyIconMapper;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionEntryDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionInputDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionPageDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionWeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeRivenAuctionParseDTO.AmbiguousWeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeRivenAuctionParseDTO.ResolvedDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeRivenAuctionParseDTO;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketAuctionQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeMarketAuctionVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenPriceTrendVO.HistoryVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenPriceTrendVO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketService;
import com.nnm.bot.warframe.runtime.service.market.impl.WarframeMarketWeaponMatcherImpl;
import com.nnm.bot.warframe.runtime.service.market.impl.WarframeRivenAuctionInputServiceImpl;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenAuctionReviewService;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenPriceHistoryService;
import com.nnm.bot.warframe.runtime.service.riven.impl.WarframeRivenPriceTrendServiceImpl;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

class MarketRivenPluginTest {
    private final MarketRivenPlugin plugin = new MarketRivenPlugin();
    private final WarframeMarketService service = mock(WarframeMarketService.class);
    private final WarframeItemResolverService resolver = mock(WarframeItemResolverService.class);
    private final WarframeRivenWeaponService weaponService = mock(WarframeRivenWeaponService.class);
    private final WarframeMarketWeaponMatcherImpl matcher = new WarframeMarketWeaponMatcherImpl();
    private final WarframeRivenAuctionInputServiceImpl rivenAuctionInputService =
        new WarframeRivenAuctionInputServiceImpl();
    private final WarframeCommunityCatalogService community = mock(WarframeCommunityCatalogService.class);
    private final WarframeRivenAttributeService definitions = mock(WarframeRivenAttributeService.class);

    @BeforeEach
    void setUp() {
        WarframeMarketItemMatcherImpl itemMatcher = new WarframeMarketItemMatcherImpl();
        WarframeOfficialLookupService lookup = mock(WarframeOfficialLookupService.class);
        WarframeOfficialNameDTO vesper = new WarframeOfficialNameDTO(1L, "/Vesper77",
            WarframeOfficialDataDomain.WEAPON.domainCode(), "Vesper 77", "夜语者 77", null, null, null, null);
        when(lookup.nameIndex(WarframeOfficialDataDomain.WEAPON))
            .thenReturn(new WarframeOfficialNameIndexDTO(Map.of(vesper.bkey(), vesper),
                Map.of("vesper77", List.of(vesper.bkey()), "夜语者77", List.of(vesper.bkey()))));
        ReflectionTestUtils.setField(itemMatcher, "warframeOfficialLookupService", lookup);
        ReflectionTestUtils.setField(plugin, "warframeMarketItemMatcher", itemMatcher);
        ReflectionTestUtils.setField(plugin, "warframeCurrencyIconMapper", mock(WarframeCurrencyIconMapper.class));
        ReflectionTestUtils.setField(plugin, "warframeMarketService", service);
        ReflectionTestUtils.setField(matcher, "warframeItemResolverService", resolver);
        ReflectionTestUtils.setField(matcher, "warframeRivenWeaponService", weaponService);
        when(resolver.resolvePublicName(any())).thenReturn(WarframeItemResolutionDTO.notFound());
        ReflectionTestUtils.setField(plugin, "warframeRivenAuctionInputService", rivenAuctionInputService);
        ReflectionTestUtils.setField(rivenAuctionInputService, "warframeMarketWeaponMatcher", matcher);
        ReflectionTestUtils.setField(rivenAuctionInputService, "warframeCommunityCatalogService", community);
        ReflectionTestUtils.setField(rivenAuctionInputService, "warframeRivenAttributeService", definitions);
        ReflectionTestUtils.setField(plugin, "warframeRivenAuctionReviewService",
            mock(WarframeRivenAuctionReviewService.class));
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
                query.positiveStats(), query.negativeStats(),
                PageResult.of(List.of(seller("Seller", 75)), query.page(), 10, 30), query.requireNegative()));
        });
    }

    /** 别名通过公共服务供给，紫卡挂牌仍取当前目录中的武器族。 */
    @Test
    void playerAliasResolvesToCurrentNukorListing() throws Exception {
        when(resolver.auctionWeaponSearchTerms("波波枪")).thenReturn(List.of("波波枪", "Nukor"));
        when(service.fetchAuctionWeapons("riven"))
            .thenReturn(List.of(item("nukor", "Nukor", "努寇微波枪"), item("sonicor", "Sonicor", "超音波冲击枪")));
        assertThat(runCommand(invocation("波波枪")).successful()).isTrue();
        assertThat(captureQuery().weaponSlug()).isEqualTo("nukor");
    }

    /** 紫卡只纠正已分出的武器词，连写的词条、负面要求和页码仍按原规则解析。 */
    @Test
    void correctsJoinedPlayerAliasAndPreservesFilters() throws Exception {
        when(resolver.suggestAliasNames("波波抢")).thenReturn(List.of("波波枪"));
        when(resolver.auctionWeaponSearchTerms("波波枪")).thenReturn(List.of("波波枪", "Nukor"));
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("nukor", "Nukor", "努寇微波枪")));
        assertThat(runCommand(invocation("波波抢多重有负 2")).successful()).isTrue();
        assertThat(captureQuery()).satisfies(query -> {
            assertThat(query.weaponSlug()).isEqualTo("nukor");
            assertThat(query.positiveStats()).containsExactly("multishot");
            assertThat(query.requireNegative()).isTrue();
            assertThat(query.page()).isEqualTo(2);
        });
    }

    /** 多词武器的数字属于本体，另一独立数字才是页码。 */
    @Test
    void separatesWeaponModelNumberFromAuctionPage() throws Exception {
        WarframeMarketAuctionWeaponDTO weapon = item("vesper_77", "Vesper 77", "夜语者 77");
        assertThat(plugin.parse(invocation("Vesper 77")).page()).isEqualTo(1);
        WarframeMarketAuctionInputDTO input = plugin.parse(invocation("多重 2 夜语者 77"));
        assertThat(input.page()).isEqualTo(2);
        assertThat(rivenAuctionInputService.parse(input.tokens(), List.of(weapon)))
            .isInstanceOfSatisfying(ResolvedDTO.class, criteria -> {
                assertThat(criteria.weapon()).isEqualTo(weapon);
                assertThat(criteria.positiveStats()).containsExactly("multishot");
            });
        verifyNoInteractions(service);
    }

    /** 变体归入同族的挂牌，余下词条仍归拍卖解析器，目录缺货时不能猜其他武器。 */
    @Test
    void mapsVerifiedVariantToListedFamilyAndPreservesFilters() throws Exception {
        WarframeRivenWeaponDTO variant = new WarframeRivenWeaponDTO("/IgnisWraith", "伊格尼斯·亡魂", "Ignis Wraith", null);
        when(weaponService.exactNames("Ignis Wraith")).thenReturn(List.of(variant));
        when(weaponService.family("/IgnisWraith")).thenReturn(Optional
            .of(new WarframeRivenFamilyDTO(variant, List.of(variant), "ignis", "rifle", "rifle", BigDecimal.ONE)));
        WarframeMarketAuctionWeaponDTO ignis = item("ignis", "Ignis", "伊格尼斯");
        List<String> input = List.of("Ignis", "Wraith", "多重", "有负");
        assertThat(rivenAuctionInputService.parse(input, List.of(ignis))).isInstanceOfSatisfying(ResolvedDTO.class,
            resolved -> {
                assertThat(resolved.weapon()).isEqualTo(ignis);
                assertThat(resolved.positiveStats()).containsExactly("multishot");
                assertThat(resolved.requireNegative()).isTrue();
            });
        assertThat(rivenAuctionInputService.parse(input, List.of()))
            .isInstanceOf(WarframeRivenAuctionParseDTO.InvalidDTO.class);
    }

    /** 紫卡查询按变体纠错后归族，连写和空格分隔的词条都必须保留。 */
    @Test
    void resolvesCorrectedVariantBeforeApplyingRivenFilters() throws Exception {
        WarframeRivenWeaponDTO variant = new WarframeRivenWeaponDTO("/KuvaNukor", "赤毒·努寇微波枪", "Kuva Nukor", null);
        when(resolver.suggestWeaponNames("赤毒努克微波")).thenReturn(List.of(new WarframeOfficialNameDTO(1L, "/KuvaNukor",
            WarframeOfficialDataDomain.WEAPON.domainCode(), "Kuva Nukor", "赤毒·努寇微波枪", null, null, null, null)));
        when(weaponService.family("/KuvaNukor")).thenReturn(Optional
            .of(new WarframeRivenFamilyDTO(variant, List.of(variant), "nukor", "pistol", "pistol", BigDecimal.ONE)));
        WarframeMarketAuctionWeaponDTO nukor = item("nukor", "Nukor", "努寇微波枪");
        for (List<String> input : List.of(List.of("赤毒努克微波", "多重", "有负"), List.of("赤毒努克微波多重", "有负"))) {
            assertThat(rivenAuctionInputService.parse(input, List.of(nukor))).as(input.toString())
                .isInstanceOfSatisfying(ResolvedDTO.class, resolved -> {
                    assertThat(resolved.weapon()).isEqualTo(nukor);
                    assertThat(resolved.positiveStats()).containsExactly("multishot");
                    assertThat(resolved.requireNegative()).isTrue();
                });
        }
        assertThat(rivenAuctionInputService.parse(List.of("赤毒努克微波"), List.of()))
            .isInstanceOf(WarframeRivenAuctionParseDTO.InvalidDTO.class);
    }

    /** 已识别的非武器不能因为恰好嵌在挂牌名里而形成查询。 */
    @Test
    void doesNotResolveFrameAliasesAsWeaponFragments() throws Exception {
        when(resolver.auctionWeaponSearchTerms("玻璃甲")).thenReturn(List.of("Gara"));
        when(resolver.auctionWeaponSearchTerms("灰烬")).thenReturn(List.of("Ash"));
        List<WarframeMarketAuctionWeaponDTO> weapons =
            List.of(item("akjagara", "Akjagara", "Akjagara"), item("kuva_shildeg", "Kuva Shildeg", "赤毒希尔德"));
        for (String name : List.of("灰烬", "玻璃甲"))
            assertThat(rivenAuctionInputService.parse(List.of(name), weapons))
                .isInstanceOf(WarframeRivenAuctionParseDTO.InvalidDTO.class);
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

    /** 拍卖选择保留武器以外的条件，选定后才按原命令加载挂牌。 */
    @Test
    void ambiguousFragmentsReturnWeaponsAndRetainFilters() throws Exception {
        when(service.fetchAuctionWeapons("riven"))
            .thenReturn(List.of(item("sample", "Sample", "努倭微波枪"), item("nukor", "Nukor", "努寇微波枪")));

        CommandResult result = runCommand(invocation("微波枪 多重 有负 离线 2"));

        assertThat(result.successful()).isFalse();
        ReplyBlock.Navigation choices = (ReplyBlock.Navigation)result.blocks().getLast();
        assertThat(choices.commands()).extracting(choice -> choice.arguments().getFirst().value())
            .containsExactly("nukor 多重 有负 离线 2", "sample 多重 有负 离线 2");
        verify(service, never()).queryAuctions(any());
        runCommand(invocation(choices.commands().getFirst().arguments().getFirst().value()));
        verify(service).queryAuctions(
            argThat(query -> query.weaponSlug().equals("nukor") && query.positiveStats().equals(List.of("multishot"))
                && query.requireNegative() && query.offlineOnly() && query.page() == 2));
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
        when(community.rivenAliases()).thenReturn(
            List.of(attribute("多 重", "multishot"), attribute("爆伤", "critical_damage"), attribute("后坐力", "recoil")));
        CommandInvocation invocation = invocation("努倭寇微波枪 多 重 爆伤 负 后坐力 3");

        assertThat(plugin.parse(invocation).page()).isEqualTo(3);
        WarframeRivenAuctionParseDTO parsed =
            rivenAuctionInputService.parse(plugin.parse(invocation).tokens(), List.of(weapon));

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

        assertThat(parsed).isEqualTo(new AmbiguousWeaponDTO(List.of(firstWeapon, secondWeapon), List.of("多重")));
        verifyNoInteractions(definitions, community, service);
    }

    @Test
    void equallyLikelyTyposOfferChoicesWithoutQueryingAuctions() throws Exception {
        when(service.fetchAuctionWeapons("riven"))
            .thenReturn(List.of(item("sample", "Sample", "努倭微波枪"), item("nukor", "Nukor", "努寇微波枪")));

        CommandResult result = runCommand(invocation("努倭寇微波枪 多重 负任意 3"));

        assertThat(result.successful()).isFalse();
        assertThat(((ReplyBlock.Navigation)result.blocks().getLast()).commands())
            .extracting(choice -> choice.arguments().getFirst().value())
            .containsExactlyInAnyOrder("nukor 多重 负任意 3", "sample 多重 负任意 3");
        verify(service, never()).queryAuctions(any());
    }

    @Test
    void auctionsAndTrendResolveOkinaThroughTheSameCatalog() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("okina", "Okina", "翁")));
        when(resolver.auctionWeaponSearchTerms("翁")).thenReturn(List.of("Okina", "Okina Prime"));
        CommandResult auction = runCommand(invocation("翁"));
        assertThat(captureQuery().weaponSlug()).isEqualTo("okina");

        WarframeRivenPriceTrendServiceImpl prices = new WarframeRivenPriceTrendServiceImpl();
        ReflectionTestUtils.setField(prices, "warframeMarketService", service);
        ReflectionTestUtils.setField(prices, "warframeMarketWeaponMatcher", matcher);
        WarframeRivenWeaponService catalog = mock(WarframeRivenWeaponService.class);
        WarframeRivenWeaponDTO okina = new WarframeRivenWeaponDTO("/okina", "翁", "Okina", null);
        when(catalog.families())
            .thenReturn(List.of(new WarframeRivenFamilyDTO(okina, List.of(okina), "okina", "melee", "melee", null)));
        ReflectionTestUtils.setField(prices, "warframeRivenWeaponService", catalog);
        WarframeRivenPriceHistoryService history = mock(WarframeRivenPriceHistoryService.class);
        when(history.find("okina")).thenReturn(new HistoryVO("pc", 0, 0, null, null, null, null, List.of(), false));
        ReflectionTestUtils.setField(prices, "warframeRivenPriceHistoryService", history);
        RivenPriceTrendPlugin trend = new RivenPriceTrendPlugin();
        ReflectionTestUtils.setField(trend, "warframeRivenPriceTrendService", prices);
        ReflectionTestUtils.setField(trend, "warframeCurrencyIconMapper", mock(WarframeCurrencyIconMapper.class));

        String linkedSlug = links(auction).getLast().arguments().getFirst().value();
        for (String input : List.of("翁", linkedSlug)) {
            CommandInvocation invocation =
                new CommandInvocation(mock(BotMessageContext.class), "riven-price-trend", "走势", input);
            CommandResult result = trend.handle(invocation, trend.parse(invocation));
            assertThat(CommandReplyTestData.data(result)).isInstanceOfSatisfying(WarframeRivenPriceTrendVO.class,
                data -> {
                    assertThat(data.marketSlug()).isEqualTo("okina");
                    assertThat(data.weaponName()).isEqualTo("翁");
                    assertThat(data.description()).isEqualTo("可用于 翁 的裂罅 MOD。");
                    assertThat(data.history().points()).isEmpty();
                    assertThat(data.history().platform()).isEqualTo("pc");
                });
            ReplyBlock.HtmlData<?> block = (ReplyBlock.HtmlData<?>)result.blocks().getFirst();
            assertThat(block.templateData()).isInstanceOfSatisfying(ChartedVO.class,
                view -> assertThat(view.data()).isSameAs(block.data()));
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
        assertThat(runCommand(invocation("拉特昂 多重 暴击 爆伤 负任意"))).isNull();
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

    /** 默认无在线卖家时只提供明确的离线入口。 */
    @Test
    void offersOfflineSearchKeepingStats() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("latron", "Latron")));
        doAnswer(invocation -> {
            WarframeMarketAuctionQuery query = invocation.getArgument(0);
            return Optional.of(new WarframeMarketAuctionPageDTO(query.type(), query.weaponName(), query.weaponSlug(),
                query.positiveStats(), query.negativeStats(), PageResult.of(List.of(), 1, 6, 0),
                query.requireNegative()));
        }).when(service).queryAuctions(any());
        CommandResult result = runCommand(invocation("latron 暴击 负任意"));
        assertThat(captureQuery().offlineOnly()).isFalse();
        assertThat(links(result)).extracting(RelatedCommand::title).containsExactly("查看离线");
        assertThat(links(result).getFirst().arguments().getFirst().value()).isEqualTo("latron critical_chance 负任意 离线");
    }

    /** 翻页保持显式的离线选择。 */
    @Test
    void retainsOfflineModeOnNextPage() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("latron", "Latron")));
        CommandResult result = runCommand(invocation("latron critical_chance 负任意 离线 2"));
        assertThat(captureQuery().offlineOnly()).isTrue();
        assertThat(links(result)).extracting(link -> link.arguments().getFirst().value())
            .contains("latron critical_chance 负任意 离线 3");
    }

    @Test
    void combinesOneImageWithFirstBuyoutWhisperAndNavigation() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("latron", "Latron")));
        doAnswer(invocation -> {
            WarframeMarketAuctionQuery query = invocation.getArgument(0);
            return Optional.of(new WarframeMarketAuctionPageDTO(query.type(), query.weaponName(), query.weaponSlug(),
                query.positiveStats(), query.negativeStats(),
                PageResult.of(
                    List.of(seller("AuctionOnly", null), seller("FirstSeller", 75), seller("SecondSeller", 90)),
                    query.page(), 10, 60),
                query.requireNegative()));
        }).when(service).queryAuctions(any());

        CommandResult result = runCommand(invocation("latron 暴击 2"));

        assertThat(result.blocks()).hasSize(3);
        assertThat(result.blocks().getFirst()).isInstanceOf(ReplyBlock.HtmlData.class);
        assertThat(result.blocks().get(1)).isEqualTo(new ReplyBlock.Text(
            "/w FirstSeller Hi! I want to buy: \"Latron Riven\" for 75 platinum. (warframe.market)", true, List.of()));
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

        assertThat(runCommand(invocation("latron Critical Chance"))).isNull();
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
            assertThat(runCommand(invocation("latron " + condition))).as(condition).isNull();
        }
        for (String condition : List.of("Critical", "Critical Chance unknown", "负面", "负 负任意")) {
            assertThat(runCommand(invocation("latron " + condition))).as(condition).isNull();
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

    /** 中文武器及词条通过 wr 筛选，市场卡片只接收武器名和报价。 */
    @Test
    void parsesBurstonWithWeakPointDamageAndAnyNegative() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("burston", "Burston", "伯斯顿")));
        when(definitions.definitions()).thenReturn(List.of(definition("multishot", "多重射击"),
            definition("weak_point_damage", "弱点伤害"), definition("critical_damage", "暴击伤害")));

        CommandResult result =
            runCommand(new CommandInvocation(mock(BotMessageContext.class), "market-riven", "wr", "伯斯顿 弱点伤害 多重 爆伤 有负"));

        WarframeMarketAuctionQuery query = captureQuery();
        assertThat(query.weaponSlug()).isEqualTo("burston");
        assertThat(query.positiveStats()).containsExactly("critical_damage", "multishot", "weak_point_damage");
        assertThat(query.negativeStats()).isEmpty();
        assertThat(query.requireNegative()).isTrue();
        assertThat(CommandReplyTestData.data(result)).isInstanceOfSatisfying(WarframeMarketAuctionVO.class,
            auction -> assertThat(auction.weapon()).isEqualTo("伯斯顿"));
    }

    /** 连写的「有负」也维持武器、正面词条与任意负面的边界。 */
    @Test
    void recognizesAnyNegativeWhenJoinedToTheWeaponOrAttributes() throws Exception {
        WarframeMarketAuctionWeaponDTO burston = item("burston", "Burston", "伯斯顿");

        assertThat(rivenAuctionInputService.parse(List.of("伯斯顿有负"), List.of(burston)))
            .isInstanceOfSatisfying(ResolvedDTO.class, criteria -> {
                assertThat(criteria.positiveStats()).isEmpty();
                assertThat(criteria.requireNegative()).isTrue();
            });
        assertThat(rivenAuctionInputService.parse(List.of("伯斯顿多重有负"), List.of(burston)))
            .isInstanceOfSatisfying(ResolvedDTO.class, criteria -> {
                assertThat(criteria.positiveStats()).containsExactly("multishot");
                assertThat(criteria.requireNegative()).isTrue();
            });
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
        assertThat(runCommand(invocation("latron 多双爆"))).isNull();
        verify(service, never()).queryAuctions(any());
    }

    @Test
    void handlesJoinedAttributesAndRejectsInvalidCombinations() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("latron", "Latron")));
        runCommand(invocation("latron 多重暴击爆伤负任意"));
        WarframeMarketAuctionQuery query = captureQuery();
        assertThat(query.positiveStats()).containsExactly("critical_chance", "critical_damage", "multishot");
        assertThat(query.requireNegative()).isTrue();
        clearInvocations(service);
        for (String conditions : List.of("多重 多重", "多重 负多重", "负多双爆", "基双爆 多重", "负", "暴击负后坐力负爆伤")) {
            assertThat(runCommand(invocation("latron " + conditions))).isNull();
        }
        verify(service, never()).queryAuctions(any());
    }

    /** 守望者的连写输入与分开书写应得到同一组正负词条。 */
    @Test
    void joinedNegativeMatchesSpacedFiltersForVectis() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("vectis", "Vectis", "守望者")));
        when(definitions.definitions()).thenReturn(List.of(definition("base_damage_/_melee_damage", "伤害"),
            definition("critical_chance", "+暴击几率"), definition("critical_damage", "暴击伤害"),
            definition("status_duration", "触发时间"), definition("multishot", "多重射击")));
        when(community.rivenAliases())
            .thenReturn(List.of(attribute("爆率", "critical_chance"), attribute("爆伤", "critical_damage"),
                attribute("触发时间", "status_duration"), attribute("基伤", "base_damage_/_melee_damage"),
                attribute("多双爆", "multishot,critical_chance,critical_damage")));

        for (String input : List.of("守望者 伤害爆率爆伤负触发时间", "守望者 伤害爆率爆伤负面触发时间", "守望者 伤害 爆率 爆伤 负 触发时间", "守望者伤害爆率爆伤负触发时间",
            "守望者基伤爆率 爆伤 负触发时间")) {
            clearInvocations(service);
            assertThat(runCommand(invocation(input))).as(input).isNotNull();
            WarframeMarketAuctionQuery query = captureQuery();
            assertThat(query.weaponSlug()).isEqualTo("vectis");
            assertThat(query.positiveStats()).containsExactly("base_damage_/_melee_damage", "critical_chance",
                "critical_damage");
            assertThat(query.negativeStats()).containsExactly("status_duration");
            assertThat(query.requireNegative()).isFalse();
        }
        clearInvocations(service);
        assertThat(runCommand(invocation("守望者 多双爆负触发时间"))).isNotNull();
        WarframeMarketAuctionQuery query = captureQuery();
        assertThat(query.positiveStats()).containsExactly("critical_chance", "critical_damage", "multishot");
        assertThat(query.negativeStats()).containsExactly("status_duration");
    }

    /** 枪械和近战使用同一个市场伤害筛选编码。 */
    @Test
    void damageAliasesUseSharedMarketCodeForGunsAndMelee() throws Exception {
        when(service.fetchAuctionWeapons("riven"))
            .thenReturn(List.of(item("vectis", "Vectis", "守望者"), item("orthos", "Orthos", "欧特鲁斯")));
        when(definitions.definitions()).thenReturn(List.of(definition("base_damage_/_melee_damage", "伤害")));
        when(community.rivenAliases()).thenReturn(List.of(attribute("基伤", "base_damage_/_melee_damage")));

        for (String weapon : List.of("vectis", "orthos")) {
            for (String alias : List.of("伤害", "基伤")) {
                clearInvocations(service);
                assertThat(runCommand(invocation(weapon + " " + alias))).isNotNull();
                WarframeMarketAuctionQuery query = captureQuery();
                assertThat(query.weaponSlug()).isEqualTo(weapon);
                assertThat(query.positiveStats()).containsExactly("base_damage_/_melee_damage");
            }
        }
    }

    @Test
    void unknownWeaponOrAttributeNeverReachesAuctionApi() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("latron", "Latron")));

        assertThat(runCommand(invocation("latron 错误词条"))).isNull();
        verify(service, never()).queryAuctions(any());
    }

    @Test
    void unavailableCatalogDoesNotSendGuessedSlug() {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of());

        assertThat(CommandReplyTestData.text(runCommand(invocation("latron")))).contains("暂时无法获取拍卖武器目录");
        verify(service, never()).queryAuctions(any());
    }

    @Test
    void ambiguousAttributeDoesNotTriggerAnAuctionReply() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("latron", "Latron")));
        when(community.rivenAliases())
            .thenReturn(List.of(attribute("暴击", "critical_chance"), attribute("暴击", "critical_damage")));

        assertThat(runCommand(invocation("latron 暴击"))).isNull();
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
            assertThat(runCommand(invocation("latron " + condition))).as(condition).isNull();
        }
        verify(service, never()).queryAuctions(any());
    }

    @Test
    void aliasCannotSupplyDefinitionWhenFormalCatalogIsEmpty() throws Exception {
        when(service.fetchAuctionWeapons("riven")).thenReturn(List.of(item("latron", "Latron")));
        when(definitions.definitions()).thenReturn(List.of());

        assertThat(runCommand(invocation("latron 多重"))).isNull();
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

    /** 构造普通拍卖或可一口价买入的挂牌。 */
    private static WarframeMarketAuctionEntryDTO seller(String name, Integer buyout) {
        return new WarframeMarketAuctionEntryDTO(name, name, "ingame", "游戏中", 12, 25, buyout, null, buyout != null,
            null, null);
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
