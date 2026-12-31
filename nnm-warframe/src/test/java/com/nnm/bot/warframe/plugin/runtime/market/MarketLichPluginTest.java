package com.nnm.bot.warframe.plugin.runtime.market;

import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeItemResolutionDTO;
import com.nnm.bot.warframe.runtime.mapper.market.WarframeCurrencyIconMapper;
import com.nnm.bot.common.response.PageResult;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketItemMatcher;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeItemResolverService;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionEntryDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionPageDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionWeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketAuctionQuery;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketService;
import com.nnm.bot.warframe.runtime.service.market.impl.WarframeMarketWeaponMatcherImpl;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 验证玄骸拍卖的输入优先级、候选顺序和页码。 */
class MarketLichPluginTest {
    private final MarketLichPlugin plugin = new MarketLichPlugin();
    private final WarframeMarketService market = mock(WarframeMarketService.class);
    private final WarframeItemResolverService resolver = mock(WarframeItemResolverService.class);

    @BeforeEach
    void setUp() {
        WarframeMarketItemMatcher itemMatcher = mock(WarframeMarketItemMatcher.class);
        when(itemMatcher.groupMarketName(anyList(), any())).thenAnswer(call -> call.getArgument(0));
        ReflectionTestUtils.setField(plugin, "warframeMarketItemMatcher", itemMatcher);
        ReflectionTestUtils.setField(plugin, "warframeCurrencyIconMapper", mock(WarframeCurrencyIconMapper.class));
        WarframeMarketWeaponMatcherImpl matcher = new WarframeMarketWeaponMatcherImpl();
        ReflectionTestUtils.setField(matcher, "warframeItemResolverService", resolver);
        when(resolver.resolvePublicName(any())).thenReturn(WarframeItemResolutionDTO.notFound());
        ReflectionTestUtils.setField(plugin, "warframeMarketWeaponMatcher", matcher);
        ReflectionTestUtils.setField(plugin, "warframeMarketService", market);
        when(market.fetchAuctionWeapons("lich"))
            .thenReturn(List.of(new WarframeMarketAuctionWeaponDTO("kuva_zarr", "", "Kuva Zarr", "赤毒沙皇"),
                new WarframeMarketAuctionWeaponDTO("kuva_bramma", "", "Kuva Bramma", "赤毒布拉玛")));
        when(market.queryAuctions(any())).thenAnswer(call -> {
            WarframeMarketAuctionQuery query = call.getArgument(0);
            WarframeMarketAuctionEntryDTO sale =
                new WarframeMarketAuctionEntryDTO("1", "Seller", "ingame", "游戏中", null, 20, 20, null, true, null, null);
            return Optional.of(new WarframeMarketAuctionPageDTO(query.type(), query.weaponName(), query.weaponSlug(),
                List.of(), List.of(), PageResult.of(List.of(sale), query.page(), 5, 20), false));
        });
    }

    @Test
    void configuredAliasAndCompleteSlugUseTheSameWeaponAndPage() {
        when(resolver.auctionWeaponSearchTerms("炸船")).thenReturn(List.of("Kuva Zarr"));

        assertThat(invoke("炸船 2").successful()).isTrue();
        assertThat(invoke("kuva_zarr").successful()).isTrue();
        verify(market).queryAuctions(argThat(query -> query.weaponSlug().equals("kuva_zarr") && query.page() == 2));
        verify(market).queryAuctions(argThat(query -> query.weaponSlug().equals("kuva_zarr") && query.page() == 1));
    }

    @Test
    void matchingFragmentsAndCorrectingTyposKeepTheRequestedPage() {
        assertThat(invoke("布拉玛 2").successful()).isTrue();
        assertThat(invoke("赤毒布啦玛 3").successful()).isTrue();
        verify(market).queryAuctions(argThat(query -> query.weaponSlug().equals("kuva_bramma") && query.page() == 2));
        verify(market).queryAuctions(argThat(query -> query.weaponSlug().equals("kuva_bramma") && query.page() == 3));
    }

    /** 玄骸按本类目录纠错并保留变体，不复用紫卡拍卖的基础武器挂牌。 */
    @Test
    void correctsShortenedWeaponInsideLichCatalog() {
        when(market.fetchAuctionWeapons("lich"))
            .thenReturn(List.of(new WarframeMarketAuctionWeaponDTO("kuva_nukor", "", "Kuva Nukor", "赤毒·努寇微波枪")));
        assertThat(invoke("赤毒努克微波 2").successful()).isTrue();
        verify(market).queryAuctions(argThat(query -> query.weaponSlug().equals("kuva_nukor") && query.page() == 2));
        verify(resolver, never()).suggestWeaponNames(any());
    }

    @Test
    void ambiguousFragmentsOfferLichWeaponsWithoutQueryingOrders() {
        CommandResult prompt = invoke("赤毒 2");
        assertThat(prompt.successful()).isFalse();
        assertThat(((ReplyBlock.Navigation)prompt.blocks().getLast()).commands())
            .extracting(choice -> choice.arguments().getFirst().value())
            .containsExactly("kuva_bramma 2", "kuva_zarr 2");
        verify(market, never()).queryAuctions(any());
    }

    private CommandResult invoke(String arguments) {
        CommandInvocation invocation =
            new CommandInvocation(mock(BotMessageContext.class), "market-lich", "玄骸拍卖", arguments);
        return plugin.handle(invocation, plugin.parse(invocation));
    }
}
