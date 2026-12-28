package com.nnm.bot.warframe.plugin.runtime.market;

import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketScreenshotDTO;
import com.nnm.bot.warframe.runtime.mapper.market.WarframeCurrencyIconMapper;
import com.nnm.bot.core.messaging.service.MessageInputService;
import com.nnm.bot.core.plugin.api.CommandInput;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketCommandDTO;

import com.nnm.bot.warframe.persistent.curated.service.reference.impl.WarframeItemResolverServiceImpl;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.OrderFilter;

import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemSummaryDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketOrderEntryDTO;
import static com.nnm.bot.warframe.runtime.constant.WarframeWorldStateDisplayConstants.DUCATS_CURRENCY_KEY;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketOrderPageDTO;

import com.fasterxml.jackson.databind.JsonNode;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.warframe.persistent.official.parser.input.WarframeOfficialInputParser;
import com.nnm.bot.warframe.persistent.official.pojo.dto.support.OfficialObjectDTO;
import com.nnm.bot.common.response.PageResult;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.warframe.plugin.CommandReplyTestData;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeMarketOrderVO;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketBatchPriceQuery;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketOrderQuery;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameIndexDTO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialLookupService;
import com.nnm.bot.warframe.runtime.service.market.impl.WarframeMarketItemMatcherImpl;
import java.util.Map;
import java.util.Collections;
import java.util.function.Function;
import java.util.stream.Collectors;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeWorldStateRecordEnrichmentService;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketBatchPriceService;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialRecordReadService;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeItemResolverService;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityRecordDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityRecordDTO.AliasDTO;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeItemMatchSource;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemResolutionDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeMarketSearchTermDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemMatchDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import com.nnm.bot.warframe.support.DatasetCacheTestSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class MarketPluginTest {
    private final MarketPlugin plugin = new MarketPlugin();
    private final WarframeItemResolverService resolver = mock(WarframeItemResolverService.class);
    private final WarframeMarketService service = mock(WarframeMarketService.class);
    private final WarframeOfficialLookupService lookup = mock(WarframeOfficialLookupService.class);
    private final WarframeMarketItemMatcherImpl matcher = new WarframeMarketItemMatcherImpl();
    private final WarframeMarketOrderPageDTO response =
        new WarframeMarketOrderPageDTO("测试商品", "query", "slug", "pc", OrderFilter.ALL, false, null,
            PageResult.of(List.of(order("Seller", "sell", 20, null)), 1, 10, 1), "20 白金", "", null, List.of());

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(plugin, "warframeCurrencyIconMapper", mock(WarframeCurrencyIconMapper.class));
        ReflectionTestUtils.setField(plugin, "warframeWorldStateRecordEnrichmentService",
            mock(WarframeWorldStateRecordEnrichmentService.class));
        ReflectionTestUtils.setField(plugin, "warframeMarketItemMatcher", matcher);
        ReflectionTestUtils.setField(matcher, "warframeItemResolverService", resolver);
        ReflectionTestUtils.setField(matcher, "warframeOfficialLookupService", lookup);
        ReflectionTestUtils.setField(matcher, "warframeDatasetCache", DatasetCacheTestSupport.cache());
        catalog(List.of());
        ReflectionTestUtils.setField(plugin, "warframeMarketService", service);
        when(resolver.marketSearchTerms(anyString())).thenReturn(List.of());
        when(resolver.resolve(anyString())).thenReturn(WarframeItemResolutionDTO.notFound());
        when(service.queryOrders(any())).thenReturn(Optional.of(response));
    }

    /** 已采纳的套装可由社区别名、完整商品名和 slug 识别。 */
    @Test
    void adoptedCatalogResolvesKullervoFromAliasesAndSlug() {
        WarframeCommunityCatalogService community = installRealResolver();
        when(community.aliases())
            .thenReturn(List.of(new WarframeCommunityRecordDTO<>(1L, "刀哥", new AliasDTO("刀哥", "Kullervo")),
                new WarframeCommunityRecordDTO<>(2L, "刀哥 P", new AliasDTO("刀哥 P", "Kullervo Prime"))));
        catalog(List.of(item("kullervo_prime_set", "Kullervo Prime Set", "Kullervo Prime"),
            item("kullervo_prime_blueprint", "Kullervo Prime Blueprint", "Kullervo Prime蓝图")));

        for (String input : List.of("刀哥", "刀哥 P", "Kullervo Prime", "kullervo_prime_set"))
            assertThat(runCommand(invocation(input)).successful()).as(input).isTrue();

        verify(service, times(4)).queryOrders(argThat(query -> query.marketSlug().equals("kullervo_prime_set")));
        verify(service, never()).fetchItems();
        verify(lookup, atLeastOnce()).nameIndex(WarframeOfficialDataDomain.MARKET_ITEM);
    }

    /** 手打的末尾提及不影响搬运者 Prime 的商品身份、页码与筛选条件。 */
    @Test
    void resolvesCarrierPrimeWhenCopiedCommandEndsWithATextMention() {
        installRealResolver();
        catalog(List.of(item("carrier_prime_set", "Carrier Prime Set", "搬运者 Prime 一套"),
            item("carrier_prime_blueprint", "Carrier Prime Blueprint", "搬运者 Prime 蓝图")));

        assertThat(runCommand(invocation("搬运者p @沃沃")).successful()).isTrue();
        assertThat(runCommand(invocation("搬运者p　卖家 pc 2　@沃沃 @群友")).successful()).isTrue();

        verify(service)
            .queryOrders(argThat(query -> query.marketSlug().equals("carrier_prime_set") && query.page() == 1));
        verify(service).queryOrders(argThat(query -> query.marketSlug().equals("carrier_prime_set") && query.page() == 2
            && query.platform().equals("pc") && query.filter() == OrderFilter.SELL));
    }

    /** 保留图片中重复出现的格子，也保留与文字入参同名的格子。 */
    @Test
    void batchCommandPreservesEveryScreenshotCell() {
        MarketBatchPricePlugin batchPlugin = new MarketBatchPricePlugin();
        MessageInputService messageInputs = mock(MessageInputService.class);
        WarframeMarketBatchPriceService batchService = mock(WarframeMarketBatchPriceService.class);
        ReflectionTestUtils.setField(batchPlugin, "messageInputService", messageInputs);
        ReflectionTestUtils.setField(batchPlugin, "warframeMarketBatchPriceService", batchService);
        String itemName = "Saryn Prime 蓝图";
        CommandInvocation command =
            new CommandInvocation(mock(BotMessageContext.class), "market-batch-price", "查价", itemName);
        List<String> screenshotNames = Collections.nCopies(36, itemName);
        byte[] image = {1};
        when(messageInputs.readFirstImage(command)).thenReturn(Optional.of(image));
        when(batchService.readScreenshot(image)).thenReturn(new WarframeMarketScreenshotDTO(screenshotNames, false));

        WarframeMarketBatchPriceQuery query = batchPlugin.parse(command);

        assertThat(query.names()).containsExactly(itemName);
        assertThat(query.screenshot().names()).containsExactlyElementsOf(screenshotNames);
    }

    @Test
    @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "nnm.test.dataset-directory", matches = ".+")
    void releasedMarketCatalogResolvesAllLegacyChineseComponentInputs() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialRecordReadService official =
            mock(WarframeOfficialRecordReadService.class);
        com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService community =
            mock(WarframeCommunityCatalogService.class);
        com.nnm.bot.warframe.persistent.curated.service.reference.impl.WarframeItemResolverServiceImpl real =
            new WarframeItemResolverServiceImpl();
        ReflectionTestUtils.setField(real, "warframeOfficialLookupService",
            com.nnm.bot.warframe.support.DatasetCacheTestSupport.lookup(official));
        com.nnm.bot.warframe.support.DatasetCacheTestSupport.communityTargets(community);
        ReflectionTestUtils.setField(real, "warframeCommunityCatalogService", community);
        ReflectionTestUtils.setField(real, "warframeDatasetCache", DatasetCacheTestSupport.cache());
        java.nio.file.Path directory = java.nio.file.Path.of(System.getProperty("nnm.test.dataset-directory"));
        com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialSnapshotParser snapshotParser =
            new com.nnm.bot.warframe.persistent.official.parser.WarframeOfficialSnapshotParser();
        ReflectionTestUtils.setField(snapshotParser, "objectMapper", mapper);
        java.util.ArrayList<
            com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO> rows =
                new java.util.ArrayList<WarframeOfficialRecordReadDTO>();
        java.util.ArrayList<WarframeOfficialNameDTO> items = new java.util.ArrayList<>();
        for (com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot.OfficialImportRecordDTO imported : snapshotParser
            .readRecords(directory, java.util.Set.of("market/trade-items.json.gz"))) {
            JsonNode node = mapper.readTree(imported.rawJson());
            rows.add(new WarframeOfficialRecordReadDTO((long)rows.size() + 1, imported.domain(), imported.recordKey(),
                imported.path(), imported.domain().domainCode(), imported.officialName(), imported.localizedName(),
                null, null, imported.description(), null, null, node.path("slug").asText(),
                (OfficialObjectDTO)WarframeOfficialInputParser.parseCompleteJson(mapper, imported.domain(),
                    imported.rawJson())));
            items.add(item(node.path("slug").asText(), imported.officialName(), imported.localizedName()));
        }
        when(official.records(WarframeOfficialDataDomain.MARKET_ITEM)).thenReturn(rows);
        catalog(items);
        ReflectionTestUtils.setField(matcher, "warframeItemResolverService", real);
        for (String[] example : List.of(new String[] {"幻离子", "phantasma_prime_set"},
            new String[] {"幻离子枪管", "phantasma_prime_barrel"}, new String[] {"Ash机体蓝图", "ash_prime_chassis_blueprint"},
            new String[] {"Ash系统", "ash_prime_systems_blueprint"},
            new String[] {"Ash头", "ash_prime_neuroptics_blueprint"}, new String[] {"布莱顿枪机", "braton_prime_receiver"},
            new String[] {"布莱顿枪管", "braton_prime_barrel"}, new String[] {"布莱顿枪托", "braton_prime_stock"},
            new String[] {"Ash一套", "ash_prime_set"}, new String[] {"Ash套装", "ash_prime_set"},
            new String[] {"Ash蓝图", "ash_prime_blueprint"}, new String[] {"关", "guandao_prime_set"},
            new String[] {"goth", "sevagoth_prime_set"}, new String[] {"拉特盎", "latron_prime_set"},
            new String[] {"拉特盎枪管", "latron_prime_barrel"}, new String[] {"拉特盎亡魂枪管", "latron_wraith_barrel"},
            new String[] {"诗人", "nikana_prime_set"}, new String[] {"侍人", "nikana_prime_set"},
            new String[] {"Kullervo Prime", "kullervo_prime_set"},
            new String[] {"Kullervo Prime 蓝图", "kullervo_prime_blueprint"})) {
            clearInvocations(service);
            com.nnm.bot.core.plugin.api.CommandResult result = runCommand(invocation(example[0]));
            assertThat(result.successful()).as(example[0] + " => " + CommandReplyTestData.text(result)).isTrue();
            verify(service).queryOrders(argThat(query -> query.marketSlug().equals(example[1])));
        }
    }

    @Test
    void equallyRankedMarketCandidatesDoNotSilentlyPickFirstSlug() throws Exception {
        catalog(List.of(item("arcane_a", "Arcane A"), item("arcane_b", "Arcane B")));
        assertThat(runCommand(invocation("arcane"))).isNull();
        verify(service, never()).queryOrders(any());
    }

    @Test
    void shortMarketCommandsQueryOrdersForTheMatchingSet() {
        catalog(List.of(item("guandao_prime_set", "Guandao Prime Set", "关刀 Prime"),
            item("guandao_prime_blade", "Guandao Prime Blade", "关刀 Prime 刀刃"),
            item("critical_delay", "Critical Delay", "关键延迟"),
            item("sevagoth_prime_set", "Sevagoth Prime Set", "Sevagoth Prime"),
            item("sevagoth_prime_blueprint", "Sevagoth Prime Blueprint", "Sevagoth Prime蓝图")));

        assertThat(runCommand(invocation("关")).successful()).isTrue();
        assertThat(runCommand(invocation("goth")).successful()).isTrue();
        verify(service).queryOrders(argThat(query -> query.marketSlug().equals("guandao_prime_set")));
        verify(service).queryOrders(argThat(query -> query.marketSlug().equals("sevagoth_prime_set")));
    }

    @Test
    void parsesMultiwordNameAndPageIntoPojo() {
        com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketCommandDTO query =
            MarketPlugin.parseQuery("满级 买家 PC ash prime set 2", false);
        assertThat(query.itemInput()).isEqualTo("ash prime set");
        assertThat(query.platform()).isEqualTo("pc");
        assertThat(query.page()).isEqualTo(2);
        assertThat(query.maxLevel()).isTrue();
        assertThat(query.filter()).isEqualTo(OrderFilter.BUY);
        assertThat(MarketPlugin.parseQuery(null, false).itemInput()).isEmpty();
        assertThat(MarketPlugin.parseQuery("ash 99999999999999999999", false).page()).isEqualTo(Integer.MAX_VALUE);
    }

    @Test
    void pageAndTrendOptionsCanPrecedeOrFollowTheItem() {
        assertThat(MarketPlugin.parseQuery("卖家 2 拉特昂 pc 满级", false))
            .isEqualTo(MarketPlugin.parseQuery("拉特昂 满级 pc 卖家 2", false));
        assertThat(MarketPlugin.parseQuery("48 小时 满级 拉特昂 走势", true))
            .isEqualTo(MarketPlugin.parseQuery("走势 拉特昂 满级 48h", true));
    }

    /** 同一名称下套装和枪管只显示各自的目录值，WM 不展开套装。 */
    @Test
    void showsDucatsForOnlyTheSelectedProduct() {
        catalog(List.of(item("phantasma_prime_set", "Phantasma Prime Set", "幻离子 Prime"),
            item("phantasma_prime_barrel", "Phantasma Prime Barrel", "幻离子 Prime 枪管")));
        WarframeCurrencyIconMapper icons = mock(WarframeCurrencyIconMapper.class);
        ReflectionTestUtils.setField(plugin, "warframeCurrencyIconMapper", icons);
        when(icons.resolve(DUCATS_CURRENCY_KEY)).thenReturn("ducat.png");
        when(service.queryOrders(any())).thenAnswer(call -> {
            WarframeMarketOrderQuery query = call.getArgument(0);
            assertThat(query.includeSetDetails()).isFalse();
            int value = query.marketSlug().equals("phantasma_prime_set") ? 225 : 100;
            WarframeMarketItemSummaryDTO product = new WarframeMarketItemSummaryDTO(query.itemInput(), null,
                query.marketSlug(), null, null, "product.png", 1, value, null, null, null, null);
            return Optional.of(new WarframeMarketOrderPageDTO(query.itemInput(), query.itemInput(), query.marketSlug(),
                "pc", OrderFilter.ALL, false, null, response.orderPage(), "20 白金", "", product, List.of()));
        });
        WarframeMarketOrderVO whole = (WarframeMarketOrderVO)CommandReplyTestData.data(runCommand(invocation("幻离子")));
        CommandResult result = runCommand(invocation("幻离子枪管"));
        WarframeMarketOrderVO barrel = (WarframeMarketOrderVO)CommandReplyTestData.data(result);
        assertThat(whole.ducats()).isEqualTo(225);
        assertThat(whole.ducatsLabel()).isEqualTo("整套杜卡德");
        assertThat(barrel.ducats()).isEqualTo(100);
        assertThat(barrel.ducatsLabel()).isEqualTo("杜卡德金币");
        verifyNoInteractions(icons);
        ReplyBlock.HtmlData<?> block = (ReplyBlock.HtmlData<?>)result.blocks().getFirst();
        JsonNode template = new ObjectMapper().valueToTree(block.templateData());
        assertThat(template.path("ducatsIcon").asText()).isEqualTo("ducat.png");
        assertThat(template.path("itemName").asText()).isEqualTo(barrel.itemName());
        assertThat(barrel.iconUrl()).isEqualTo("product.png");
    }

    @Test
    void ashPrefersPrimeSetAndSelectsCompactCommandData() throws Exception {
        catalog(List.of(item("ash_prime_chassis", "Ash Prime Chassis"), item("ash_prime_set", "Ash Prime Set")));
        CommandResult result = runCommand(invocation("ash 2"));
        assertThat(CommandReplyTestData.data(result)).isEqualTo(WarframeMarketOrderVO.from(response));
        ArgumentCaptor<WarframeMarketOrderQuery> query = ArgumentCaptor.forClass(WarframeMarketOrderQuery.class);
        verify(service).queryOrders(query.capture());
        assertThat(query.getValue().marketSlug()).isEqualTo("ash_prime_set");
        assertThat(query.getValue().page()).isEqualTo(2);
    }

    /** 买家查询保留筛选与导航，并发送对应收购单的出售话术。 */
    @Test
    void buyOrderReplyKeepsQueryFiltersAndOffersToSell() throws Exception {
        catalog(List.of(item("primed_ravage", "Primed Ravage", "破灭 Prime")));
        WarframeMarketOrderEntryDTO buyer = order("Buyer_01", "buy", 20, 10);
        when(service.queryOrders(any()))
            .thenReturn(Optional.of(new WarframeMarketOrderPageDTO("破灭 Prime", "primed ravage", "primed_ravage", "pc",
                OrderFilter.BUY, true, 10, PageResult.of(List.of(buyer), 2, 5, 20), "", "20 白金", null, List.of())));

        CommandResult result = runCommand(invocation("满级 买家 PC primed ravage 2"));

        assertThat(result.blocks()).hasSize(3);
        assertThat(result.blocks().getFirst()).isInstanceOf(ReplyBlock.HtmlData.class);
        assertThat(result.blocks().get(1)).isEqualTo(new ReplyBlock.Text(
            "/w Buyer_01 Hi! I want to sell: \"破灭 Prime (rank 10)\" for 20 platinum. (warframe.market)", true,
            List.of()));
        assertThat(result.blocks().getLast()).isInstanceOfSatisfying(ReplyBlock.Navigation.class,
            navigation -> assertThat(navigation.commands())
                .extracting(command -> command.arguments().getFirst().value())
                .containsExactly("primed_ravage pc buy 满级 1", "primed_ravage pc buy 满级 3", "primed_ravage 满级"));
        assertThat(((ReplyBlock.Navigation)result.blocks().getLast()).commands().getLast().targetCode())
            .isEqualTo("market-trend");
    }

    /** 一页仅为首条可联系的出售单附上购买指令。 */
    @Test
    void firstContactableSellerIsTheOnlyWhisper() throws Exception {
        catalog(List.of(item("gauss_prime_set", "Gauss Prime Set", "Gauss Prime 一套")));
        List<WarframeMarketOrderEntryDTO> page = List.of(order("Buyer_02", "buy", 43, null),
            order("", "sell", 43, null), order("loregiant", "sell", 44, null), order("NextSeller", "sell", 49, null));
        when(service.queryOrders(any()))
            .thenReturn(Optional.of(new WarframeMarketOrderPageDTO("Gauss Prime 一套", "gauss", "gauss_prime_set", "pc",
                OrderFilter.ALL, false, null, PageResult.of(page, 1, 5, 9), "44 白金", "43 白金", null, List.of())));

        CommandResult result = runCommand(invocation("gauss_prime_set"));

        assertThat(result.blocks()).hasSize(3);
        assertThat(result.blocks().get(1)).isEqualTo(new ReplyBlock.Text(
            "/w loregiant Hi! I want to buy: \"Gauss Prime 一套\" for 44 platinum. (warframe.market)", true, List.of()));
    }

    /** 创建一条当前页可展示的在线订单。 */
    private static WarframeMarketOrderEntryDTO order(String userName, String orderType, int platinum, Integer rank) {
        return new WarframeMarketOrderEntryDTO(userName, orderType, userName, "1", platinum, 1, null, null, rank, null,
            null, null, "online", "在线", null);
    }

    @Test
    void aliasPlusPartUsesExpandedSearchTerms() throws Exception {
        when(resolver.marketSearchTerms("母牛机体"))
            .thenReturn(List.of(new WarframeMarketSearchTermDTO("Hildryn Chassis", WarframeItemMatchSource.ALIAS)));
        catalog(List.of(item("hildryn_prime_set", "Hildryn Prime Set"),
            item("hildryn_prime_chassis", "Hildryn Prime Chassis", "Hildryn Prime 机体")));
        runCommand(invocation("母牛机体"));
        verify(service).queryOrders(argThat(query -> query.marketSlug().equals("hildryn_prime_chassis")));
    }

    @Test
    void bareMagPrefersExactPrimeFamilyOverOrdinaryNameAndSubstringMatches() throws Exception {
        catalog(List.of(item("mag", "Mag"), item("mag_prime_chassis", "Mag Prime Chassis"),
            item("mag_prime_set", "Mag Prime Set"), item("magistar_prime_set", "Magistar Prime Set"),
            item("amalgam_serration", "Amalgam Serration")));
        runCommand(invocation("mag"));
        verify(service).queryOrders(argThat(query -> query.marketSlug().equals("mag_prime_set")));
    }

    @Test
    void explicitPartSlugAndFullNameRemainExact() throws Exception {
        catalog(List.of(item("mag_prime_chassis", "Mag Prime Chassis"), item("mag_prime_set", "Mag Prime Set")));
        runCommand(invocation("mag_prime_chassis"));
        runCommand(invocation("Mag Prime Chassis"));
        verify(service, times(2)).queryOrders(argThat(query -> query.marketSlug().equals("mag_prime_chassis")));
    }

    @Test
    void ordinaryModExactNameIsNotReplacedByPrimedVersion() throws Exception {
        catalog(List.of(item("ravage", "Ravage"), item("primed_ravage", "Primed Ravage", "破灭 Prime")));
        runCommand(invocation("ravage"));
        verify(service).queryOrders(argThat(query -> query.marketSlug().equals("ravage")));
    }

    @Test
    void realResolverCombinesNekrosAliasWithShortHeadAndChassis() throws Exception {
        WarframeCommunityCatalogService community = installRealResolver();
        when(community.aliases()).thenReturn(List
            .of(new WarframeCommunityRecordDTO<>(1L, "摸尸", new WarframeCommunityRecordDTO.AliasDTO("摸尸", "Nekros"))));
        catalog(List.of(item("nekros_prime_set", "Nekros Prime Set"),
            item("nekros_prime_chassis", "Nekros Prime Chassis", "Nekros Prime 机体"),
            item("nekros_prime_neuroptics", "Nekros Prime Neuroptics", "Nekros Prime 头部神经光元")));
        runCommand(invocation("摸尸头"));
        runCommand(invocation("摸尸机体"));
        verify(service).queryOrders(argThat(query -> query.marketSlug().equals("nekros_prime_neuroptics")));
        verify(service).queryOrders(argThat(query -> query.marketSlug().equals("nekros_prime_chassis")));
    }

    @Test
    void realResolverCombinesCommunityAliasWithMarketComponent() throws Exception {
        WarframeCommunityCatalogService community = installRealResolver();
        when(community.aliases()).thenReturn(List
            .of(new WarframeCommunityRecordDTO<>(1L, "母牛", new WarframeCommunityRecordDTO.AliasDTO("母牛", "Hildryn"))));
        catalog(List.of(item("hildryn_prime_set", "Hildryn Prime Set"),
            item("hildryn_prime_chassis", "Hildryn Prime Chassis", "Hildryn Prime 机体")));

        runCommand(invocation("母牛机体 2"));

        verify(service)
            .queryOrders(argThat(query -> query.marketSlug().equals("hildryn_prime_chassis") && query.page() == 2));
    }

    @Test
    void realResolverUsesLatronTranslationAndFindsPrimeSet() throws Exception {
        WarframeCommunityCatalogService community = installRealResolver();
        catalog(List.of(item("latron_prime_barrel", "Latron Prime Barrel"),
            item("latron_prime_set", "Latron Prime Set", "拉特昂 Prime"), item("laetum", "Laetum")));

        runCommand(invocation("拉特昂"));

        verify(service).queryOrders(argThat(query -> query.marketSlug().equals("latron_prime_set")));
    }

    @Test
    void realResolverUsesUniquelyCorrectedNameToSearchTheTradeCatalog() {
        installRealResolver();
        catalog(List.of(item("latron_prime_set", "Latron Prime Set", "拉特昂 Prime"),
            item("latron_prime_barrel", "Latron Prime Barrel", "拉特昂 Prime 枪管")));

        assertThat(runCommand(invocation("拉特外昂")).successful()).isTrue();
        verify(service).queryOrders(argThat(query -> query.marketSlug().equals("latron_prime_set")));
    }

    @Test
    void correctedWeaponNameRetainsDefaultPrimeSetAndExplicitComponent() {
        installRealResolver();
        catalog(List.of(item("latron_prime_set", "Latron Prime Set", "拉特昂 Prime"),
            item("latron_wraith_set", "Latron Wraith Set", "拉特昂·亡魂"),
            item("latron_prime_barrel", "Latron Prime Barrel", "拉特昂 Prime 枪管"),
            item("latron_wraith_barrel", "Latron Wraith Barrel", "拉特昂·亡魂 枪管")));

        assertThat(runCommand(invocation("拉特盎")).successful()).isTrue();
        assertThat(runCommand(invocation("拉特盎枪管 2")).successful()).isTrue();
        assertThat(runCommand(invocation("拉特盎亡魂枪管")).successful()).isTrue();

        verify(service).queryOrders(argThat(query -> query.marketSlug().equals("latron_prime_set")));
        verify(service)
            .queryOrders(argThat(query -> query.marketSlug().equals("latron_prime_barrel") && query.page() == 2));
        verify(service).queryOrders(argThat(query -> query.marketSlug().equals("latron_wraith_barrel")));
    }

    @Test
    void expandsShortChineseHomophonesWithoutChangingExactNames() {
        catalog(List.of(item("nikana_prime_set", "Nikana Prime Set", "侍刃 Prime"),
            item("nikana_prime_blade", "Nikana Prime Blade", "侍刃 Prime 刀刃"),
            item("unrelated_sword", "Unrelated Sword", "拾芒")));

        assertThat(runCommand(invocation("诗人")).successful()).isTrue();
        assertThat(runCommand(invocation("侍人")).successful()).isTrue();
        assertThat(runCommand(invocation("拾芒")).successful()).isTrue();

        verify(service, times(2)).queryOrders(argThat(query -> query.marketSlug().equals("nikana_prime_set")));
        verify(service).queryOrders(argThat(query -> query.marketSlug().equals("unrelated_sword")));
    }

    @Test
    void keepsOriginalAliasAndTypoEvidenceWithTheSelectedProduct() {
        WarframeCommunityCatalogService community = installRealResolver();
        when(community.aliases()).thenReturn(List
            .of(new WarframeCommunityRecordDTO<>(1L, "玻璃甲", new WarframeCommunityRecordDTO.AliasDTO("玻璃甲", "Gara"))));
        WarframeOfficialNameDTO gara = item("gara_prime_set", "Gara Prime Set", "Gara Prime");
        WarframeOfficialNameDTO latronBarrel = item("latron_prime_barrel", "Latron Prime Barrel", "拉特昂 Prime 枪管");
        WarframeOfficialNameDTO nikana = item("nikana_prime_set", "Nikana Prime Set", "侍刃 Prime");
        catalog(List.of(gara, latronBarrel, nikana));
        assertThat(matcher.match("gara_prime_set")).containsExactly(new WarframeMarketItemMatchDTO(gara,
            new WarframeMarketSearchTermDTO("gara_prime_set", WarframeItemMatchSource.INPUT)));
        assertThat(matcher.match("玻璃甲")).containsExactly(new WarframeMarketItemMatchDTO(gara,
            new WarframeMarketSearchTermDTO("gara", WarframeItemMatchSource.ALIAS)));
        assertThat(matcher.match("拉特盎枪管")).containsExactly(new WarframeMarketItemMatchDTO(latronBarrel,
            new WarframeMarketSearchTermDTO("拉特昂枪管", WarframeItemMatchSource.TYPO)));
        assertThat(matcher.match("诗人")).containsExactly(new WarframeMarketItemMatchDTO(nikana,
            new WarframeMarketSearchTermDTO("侍刃", WarframeItemMatchSource.TYPO)));
    }

    @Test
    void resolverKeepsEvidenceForNamesObtainedByCorrectingTheWeaponFamily() {
        installRealResolver();
        WarframeOfficialNameDTO latron = item("latron_prime_set", "Latron Prime Set", "拉特昂 Prime");
        catalog(List.of(latron));

        assertThat(matcher.match("拉特昂")).containsExactly(new WarframeMarketItemMatchDTO(latron,
            new WarframeMarketSearchTermDTO("latron", WarframeItemMatchSource.INPUT)));
        assertThat(matcher.match("拉特外昂")).singleElement().satisfies(match -> {
            assertThat(match.item()).isEqualTo(latron);
            assertThat(match.evidence().source()).isEqualTo(WarframeItemMatchSource.TYPO);
        });
    }

    @Test
    void ambiguousShortHomophonesDoNotTriggerAMarketReply() {
        catalog(List.of(item("nikana_prime_set", "Nikana Prime Set", "侍刃 Prime"),
            item("other_product", "Other Product", "始仁")));

        CommandResult result = runCommand(invocation("诗人"));

        assertThat(result).isNull();
        verify(service, never()).queryOrders(any());
    }

    @Test
    void compactPrimedModCommandFindsPrimedSlugAndRequestsMaxRank() throws Exception {
        WarframeCommunityCatalogService community = installRealResolver();
        catalog(List.of(item("ravage", "Ravage"), item("primed_ravage", "Primed Ravage", "破灭 Prime")));

        runCommand(invocation("破灭p满级"));

        verify(service).queryOrders(argThat(query -> query.marketSlug().equals("primed_ravage") && query.maxLevel()));
    }

    @Test
    void knownSlugStillWorksWhenCatalogIsUnavailable() {
        catalog(List.of());
        assertThat(CommandReplyTestData.data(runCommand(invocation("wukong prime set"))))
            .isEqualTo(WarframeMarketOrderVO.from(response));
        verify(service).queryOrders(argThat(query -> query.marketSlug().equals("wukong_prime_set")));
    }

    @Test
    void unknownChineseInputNeverReachesOrderApi() {
        catalog(List.of());
        assertThat(runCommand(invocation("不存在的物品"))).isNull();
        verify(service, never()).queryOrders(any());
    }

    @Test
    void serializedPageRetainsExistingTemplateFieldNames() {
        JsonNode tree = new ObjectMapper().valueToTree(response);
        assertThat(tree.path("orders").isArray()).isTrue();
        assertThat(tree.path("page").asInt()).isEqualTo(1);
        assertThat(tree.path("pageSize").asInt()).isEqualTo(10);
        assertThat(tree.has("orderPage")).isFalse();
        assertThat(tree.has("rawJson")).isFalse();
    }

    private static CommandInvocation invocation(String args) {
        return new CommandInvocation(mock(BotMessageContext.class), "market", "wm", args);
    }

    private WarframeCommunityCatalogService installRealResolver() {
        WarframeItemResolverService real = new WarframeItemResolverServiceImpl();
        WarframeCommunityCatalogService community = mock(WarframeCommunityCatalogService.class);
        ReflectionTestUtils.setField(real, "warframeCommunityCatalogService", community);
        ReflectionTestUtils.setField(real, "warframeDatasetCache", DatasetCacheTestSupport.cache());
        WarframeOfficialRecordReadService official = mock(WarframeOfficialRecordReadService.class);
        ReflectionTestUtils.setField(real, "warframeOfficialLookupService",
            com.nnm.bot.warframe.support.DatasetCacheTestSupport.lookup(official));
        com.nnm.bot.warframe.support.DatasetCacheTestSupport.communityTargets(community);
        when(official.records(WarframeOfficialDataDomain.WEAPON))
            .thenReturn(List.of(official(WarframeOfficialDataDomain.WEAPON, "Latron", "拉特昂", "/Lotus/Latron")));
        when(official.records(WarframeOfficialDataDomain.UPGRADE))
            .thenReturn(List.of(official(WarframeOfficialDataDomain.UPGRADE, "Ravage", "破灭", "/Lotus/Ravage")));
        when(official.records(WarframeOfficialDataDomain.MARKET_ITEM)).thenReturn(List.of(
            official(WarframeOfficialDataDomain.MARKET_ITEM, "Hildryn Prime Chassis", "Hildryn Prime 机体",
                "hildryn_prime_chassis"),
            official(WarframeOfficialDataDomain.MARKET_ITEM, "Nekros Prime Chassis", "Nekros Prime 机体",
                "nekros_prime_chassis"),
            official(WarframeOfficialDataDomain.MARKET_ITEM, "Nekros Prime Neuroptics", "Nekros Prime 头部神经光元",
                "nekros_prime_neuroptics")));
        ReflectionTestUtils.setField(matcher, "warframeItemResolverService", real);
        return community;
    }

    private void catalog(List<WarframeOfficialNameDTO> entries) {
        when(lookup.nameIndex(WarframeOfficialDataDomain.MARKET_ITEM)).thenReturn(new WarframeOfficialNameIndexDTO(
            entries.stream().collect(Collectors.toMap(WarframeOfficialNameDTO::bkey, Function.identity())), Map.of()));
    }

    private static WarframeOfficialNameDTO item(String slug, String name) {
        return item(slug, name, name);
    }

    private static WarframeOfficialNameDTO item(String slug, String english, String chinese) {
        return new WarframeOfficialNameDTO(1L, slug, WarframeOfficialDataDomain.MARKET_ITEM.domainCode(), english,
            chinese, null, null, null, slug);
    }

    private static WarframeOfficialRecordReadDTO official(WarframeOfficialDataDomain domain, String en, String zh,
        String key) {
        return new WarframeOfficialRecordReadDTO(1L, domain, key, domain.productPath(), domain.domainCode(), en, zh,
            null, null, null, null, null, domain == WarframeOfficialDataDomain.MARKET_ITEM ? key : null, null);
    }

    private CommandResult runCommand(CommandInvocation invocation) {
        return plugin.handle(invocation, plugin.parse(invocation));
    }
}
