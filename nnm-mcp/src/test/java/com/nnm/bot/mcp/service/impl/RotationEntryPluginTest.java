package com.nnm.bot.mcp.service.impl;

import com.nnm.bot.warframe.runtime.constant.WeeklyShopSource;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.ocr.OcrService;
import com.nnm.bot.common.ocr.OcrTextResult;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.channel.topology.BotTopologySnapshot;
import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.service.BotGroupMemberIdentityResolver;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.BotIncomingAttachmentType;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.ReferenceKind;
import com.nnm.bot.core.messaging.constant.BotMessageScope;
import com.nnm.bot.core.messaging.model.BotIncomingAttachment;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.messaging.model.BotMessageReference;
import com.nnm.bot.core.messaging.service.MessageInputService;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.execution.CommandExecutionContext;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.plugin.runtime.worldstate.AcrithisEntryPlugin;
import com.nnm.bot.warframe.plugin.runtime.worldstate.DescendiaRewardEntryPlugin;
import com.nnm.bot.warframe.plugin.runtime.worldstate.WeaponBonusEntryPlugin;
import com.nnm.bot.warframe.runtime.config.worldstate.WarframeRotationEntryProperties;
import com.nnm.bot.warframe.runtime.pojo.dto.vendor.AcrithisSelectionDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.vendor.WarframeVendorObservationDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.DescendiaRewardSelectionDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.RotationEntryDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.RotationProposalDTO;
import com.nnm.bot.warframe.runtime.service.vendor.WarframeVendorRotationService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeDescendiaService;
import com.nnm.bot.warframe.runtime.service.worldstate.impl.WarframeRotationEntryServiceImpl;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

/** 两个入口使用真实插件和待确认缓存，隔离渠道下载、识别与最终写入。 */
class RotationEntryPluginTest {
    private final WarframeRotationEntryServiceImpl entries = new WarframeRotationEntryServiceImpl();
    private final WarframeVendorRotationService vendors = mock(WarframeVendorRotationService.class);
    private final WarframeDescendiaService rewards = mock(WarframeDescendiaService.class);
    private final MessageInputService images = mock(MessageInputService.class);
    private final OcrService ocr = mock(OcrService.class);
    private final BotIncomingAttachment image = new BotIncomingAttachment(BotIncomingAttachmentType.IMAGE, "test.png",
        "image/png", null, "file", 42L, 12, 12, Map.of());

    /** 模拟群内两位已绑定的成员。 */
    @BeforeEach
    void initialize() {
        BotGroupMemberIdentityResolver members = mock(BotGroupMemberIdentityResolver.class);
        when(members.findEligibleMember(eq(1L), any())).thenAnswer(call -> {
            BotMessageContext context = call.getArgument(1);
            BotGroupMember member = new BotGroupMember();
            member.setId(Long.valueOf(context.senderId()));
            member.setQqId(context.senderId());
            return Optional.of(member);
        });
        ReflectionTestUtils.setField(entries, "botGroupMemberIdentityResolver", members);
        ReflectionTestUtils.setField(entries, "warframeRotationEntryProperties", new WarframeRotationEntryProperties());
        ReflectionTestUtils.setField(entries, "warframeVendorRotationService", vendors);
        ReflectionTestUtils.setField(entries, "warframeDescendiaService", rewards);
        ReflectionTestUtils.invokeMethod(entries, "initialize");
    }

    /** 释放未确认预览。 */
    @AfterEach
    void close() {
        ReflectionTestUtils.invokeMethod(entries, "close");
    }

    /** 三个普通插件均可从文字、附件或引用准备候选，MCP 只需要相同文字。 */
    @ParameterizedTest
    @ValueSource(strings = {WarframeCommandCodes.PROPOSE_DESCENDIA, WarframeCommandCodes.PROPOSE_ACRITHIS,
        WarframeCommandCodes.PROPOSE_WEAPON})
    void preparesAndConfirmsAsOriginalOwner(String code) {
        BotPlugin<RotationEntryDTO> plugin;
        String text;
        String imageText = "";
        DescendiaRewardSelectionDTO reward = new DescendiaRewardSelectionDTO("week", 2, "normal", "key");
        AcrithisSelectionDTO offers = new AcrithisSelectionDTO(Instant.now().plusSeconds(100), List.of("a", "b"));
        WarframeVendorObservationDTO weapon =
            new WarframeVendorObservationDTO("v", "r", "w", "火焰", new BigDecimal("52.8"));
        switch (code) {
            case WarframeCommandCodes.PROPOSE_DESCENDIA -> {
                plugin = new DescendiaRewardEntryPlugin();
                ReflectionTestUtils.setField(plugin, "warframeDescendiaService", rewards);
                imageText = "普通 第2层";
                text = imageText + " 奖励为 内融核心";
                RotationProposalDTO<DescendiaRewardSelectionDTO> proposal = new RotationProposalDTO<>(reward, text);
                when(rewards.prepareMissingReward(2, "normal", "内融核心")).thenReturn(proposal);
                when(rewards.prepareRewardFromScreenshot(eq(2), eq("normal"), any())).thenReturn(proposal);
            }
            case WarframeCommandCodes.PROPOSE_ACRITHIS -> {
                plugin = new AcrithisEntryPlugin();
                ReflectionTestUtils.setField(plugin, "warframeVendorRotationService", vendors);
                text = "商品一、商品二";
                RotationProposalDTO<AcrithisSelectionDTO> proposal = new RotationProposalDTO<>(offers, text);
                when(vendors.prepareAcrithis(List.of("商品一", "商品二"))).thenReturn(proposal);
                when(vendors.prepareAcrithisFromScreenshot(any())).thenReturn(proposal);
            }
            default -> {
                plugin = new WeaponBonusEntryPlugin();
                ReflectionTestUtils.setField(plugin, "warframeVendorRotationService", vendors);
                text = "武器 全名 火焰 52.8%";
                RotationProposalDTO<WarframeVendorObservationDTO> proposal = new RotationProposalDTO<>(weapon, text);
                when(vendors.prepareObservation("武器 全名", "火焰", weapon.bonusPercent())).thenReturn(proposal);
                when(vendors.prepareObservationFromScreenshot(any())).thenReturn(proposal);
            }
        }
        ReflectionTestUtils.setField(plugin, "messageInputService", images);
        ReflectionTestUtils.setField(plugin, "ocrService", ocr);
        ReflectionTestUtils.setField(plugin, "warframeRotationEntryService", entries);
        BotMessageContext group = message("123", List.of());
        BotMessageContext delegated = group.forMcpCommand("child", code).withExecution(group.execution());
        CommandInvocation original = new CommandInvocation(group, code, "补录", text);
        CommandInvocation request = new CommandInvocation(delegated, code, "补录", text);
        RotationEntryDTO prepared = plugin.parse(original);
        assertThat(plugin.parse(request)).isEqualTo(prepared);
        verifyNoInteractions(images, ocr);
        when(images.readSingleImage(any())).thenReturn(Optional.of(new byte[] {1}));
        when(ocr.recognize(any())).thenReturn(new OcrTextResult(text, List.of(text)));
        String ordinaryPreview = reply(plugin.handle(original, prepared));
        Matcher ordinary = Pattern.compile("补录 确认 ([a-f0-9]{16})").matcher(ordinaryPreview);
        assertThat(ordinary.find()).isTrue();
        String ordinaryKey = ordinary.group(1);
        assertThat(entries.pendingCommand(ordinaryKey)).isEmpty();
        assertThatThrownBy(() -> entries.confirm(delegated, code, ordinaryKey)).isInstanceOf(BusinessException.class);
        for (BotMessageContext source : List.of(message("123", List.of(image)),
            group.withReference(new BotMessageReference(ReferenceKind.MESSAGE_ID, "old", List.of(image)), null))) {
            CommandInvocation input = new CommandInvocation(source, code, "补录", imageText);
            RotationEntryDTO screenshot = plugin.parse(input);
            assertThat(screenshot.proposal()).isEqualTo(prepared.proposal());
            assertThat(screenshot.screenshot()).isTrue();
            assertThat(reply(plugin.handle(input, screenshot))).contains("截图识别", text, "补录 确认");
        }
        verify(ocr, times(2)).recognize(any());
        verify(rewards, never()).confirmMissingReward(any());
        verify(vendors, never()).confirmMissingAcrithis(any(), any());
        verify(vendors, never()).confirmMissingObservation(any());
        String preview = reply(plugin.handle(request, prepared));
        Matcher confirmation = Pattern.compile("nnm 确认 ([a-f0-9]{16})").matcher(preview);
        assertThat(confirmation.find()).isTrue();
        String key = confirmation.group(1);
        assertThat(entries.pendingCommand(key)).contains(code);
        BotMessageContext other = message("456", List.of()).forMcpCommand("new", code).withExecution(group.execution());
        for (BotMessageContext wrong : List.of(group, other))
            assertThatThrownBy(() -> entries.confirm(wrong, code, key)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> entries.confirm(delegated, "other", key)).isInstanceOf(BusinessException.class);
        CommandInvocation confirm = new CommandInvocation(delegated, code, "补录", "确认 " + key);
        assertThat(reply(plugin.handle(confirm, plugin.parse(confirm)))).contains("已人工确认", text);
        assertThat(entries.pendingCommand(key)).isEmpty();
        assertThatThrownBy(() -> plugin.handle(confirm, plugin.parse(confirm))).isInstanceOf(BusinessException.class);
        // 独立的普通申请可在原入口确认，重复发送同一条确认不会再次调用写服务。
        CommandInvocation nativeConfirm = new CommandInvocation(group, code, "补录", "确认 " + ordinaryKey);
        assertThat(reply(plugin.handle(nativeConfirm, plugin.parse(nativeConfirm)))).contains("已人工确认", text);
        assertThatThrownBy(() -> plugin.handle(nativeConfirm, plugin.parse(nativeConfirm)))
            .isInstanceOf(BusinessException.class);
        switch (code) {
            case WarframeCommandCodes.PROPOSE_DESCENDIA -> verify(rewards, times(2)).confirmMissingReward(reward);
            case WarframeCommandCodes.PROPOSE_ACRITHIS -> {
                verify(vendors).confirmMissingAcrithis(offers, WeeklyShopSource.AGENT);
                verify(vendors).confirmMissingAcrithis(offers, WeeklyShopSource.GROUP);
            }
            default -> verify(vendors, times(2)).confirmMissingObservation(weapon);
        }
    }

    /** 普通群命令执行前已绑定当前逻辑群。 */
    private BotMessageContext message(String user, List<BotIncomingAttachment> attachments) {
        return BotMessageContext
            .of(BotPlatform.ONEBOT, BotMessageScope.GROUP, "bot", user, "group", "message", "", "", null, attachments)
            .withExecution(new CommandExecutionContext(
                new BotTopologySnapshot.Group(1L, "群", "", true, "group", null, null, 1L), null, List.of(), null));
    }

    /** 两个入口均使用文字回执。 */
    private String reply(CommandResult commandResult) {
        return ((ReplyBlock.Text)commandResult.blocks().getFirst()).content();
    }
}
