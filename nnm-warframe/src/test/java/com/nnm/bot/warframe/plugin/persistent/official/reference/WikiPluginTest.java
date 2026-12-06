package com.nnm.bot.warframe.plugin.persistent.official.reference;

import com.nnm.bot.core.messaging.constant.BotMessageScope;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeWikiPageDTO;
import com.nnm.bot.warframe.persistent.official.constant.OfficialCommandErrorCode;
import com.nnm.bot.core.messaging.model.BotMarkdownMessage;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeWikiSearchService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WikiPluginTest {

    @Mock
    private WarframeWikiSearchService wikiSearch;
    @InjectMocks
    private WikiPlugin plugin;

    @Test
    void returnsOnlyArticleButtonsWithOneCandidatePerRow() {
        when(wikiSearch.search("候选")).thenReturn(List.of(
            new WarframeWikiPageDTO("Excalibur/Prime"), new WarframeWikiPageDTO("行动代号：雪藏的恩怨")));

        CommandResult result = plugin.handle(invocation("候选"), plugin.parse(invocation("候选")));

        assertThat(result.blocks()).singleElement().isInstanceOfSatisfying(ReplyBlock.Markdown.class, block ->
            assertThat(block.message().buttons()).containsExactly(
                new BotMarkdownMessage.Button("Excalibur/Prime", "https://warframe.huijiwiki.com/wiki/Excalibur/Prime",
                    true, 0),
                new BotMarkdownMessage.Button("行动代号：雪藏的恩怨",
                    "https://warframe.huijiwiki.com/wiki/%E8%A1%8C%E5%8A%A8%E4%BB%A3%E5%8F%B7%EF%BC%9A%E9%9B%AA%E8%97%8F%E7%9A%84%E6%81%A9%E6%80%A8",
                    true, 1)));
        assertThat(result.successful()).isTrue();
    }

    @Test
    void pagesAtFiveButtonsAndKeepsTheRequestedCandidateFirst() {
        when(wikiSearch.search("候选")).thenReturn(List.of(
            new WarframeWikiPageDTO("Forma"), new WarframeWikiPageDTO("Umbra Forma"),
            new WarframeWikiPageDTO("Excalibur"), new WarframeWikiPageDTO("Excalibur/Prime"),
            new WarframeWikiPageDTO("Excalibur/Umbra"), new WarframeWikiPageDTO("Dante"),
            new WarframeWikiPageDTO("夜枭（武器）")));

        CommandResult first = plugin.handle(invocation("候选"), plugin.parse(invocation("候选")));
        ReplyBlock.Markdown firstBlock = (ReplyBlock.Markdown)first.blocks().getFirst();
        assertThat(firstBlock.message().content()).contains("第 1–5 项，共 7 项", "wk 候选 6");
        assertThat(firstBlock.message().buttons()).extracting(BotMarkdownMessage.Button::row)
            .containsExactly(0, 1, 2, 3, 4);

        CommandResult next = plugin.handle(invocation("候选 7"), plugin.parse(invocation("候选 7")));
        ReplyBlock.Markdown nextBlock = (ReplyBlock.Markdown)next.blocks().getFirst();
        assertThat(nextBlock.message().content()).contains("第 6–7 项，共 7 项");
        assertThat(nextBlock.message().buttons()).extracting(BotMarkdownMessage.Button::label)
            .containsExactly("夜枭（武器）", "Dante");
    }

    @Test
    void sendsBatteryArticleUrlForTheLocalizedSearchName() {
        when(wikiSearch.search("奥罗金电池")).thenReturn(List.of(new WarframeWikiPageDTO("Orokin电池")));

        CommandResult result = plugin.handle(invocation("奥罗金电池"), plugin.parse(invocation("奥罗金电池")));

        ReplyBlock.Markdown block = (ReplyBlock.Markdown)result.blocks().getFirst();
        assertThat(block.message().buttons()).containsExactly(new BotMarkdownMessage.Button("Orokin电池",
            "https://warframe.huijiwiki.com/wiki/Orokin%E7%94%B5%E6%B1%A0", true, 0));
    }

    @Test
    void rejectsAnInvalidCandidateNumber() {
        when(wikiSearch.search("暗影福马"))
            .thenReturn(List.of(new WarframeWikiPageDTO("Umbra Forma")));

        assertThatThrownBy(() -> plugin.handle(invocation("暗影福马 2"), plugin.parse(invocation("暗影福马 2"))))
            .isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getCode()).isEqualTo(OfficialCommandErrorCode.WIKI_CHOICE_INVALID.getCode()));
    }

    @Test
    void rejectsUnmatchedInputWithoutMakingAUrl() {
        when(wikiSearch.search("未知物品")).thenReturn(List.of());

        assertThatThrownBy(() -> plugin.handle(invocation("未知物品"), plugin.parse(invocation("未知物品"))))
            .isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getCode()).isEqualTo(OfficialCommandErrorCode.WIKI_PAGE_NOT_FOUND.getCode()));
    }

    private static CommandInvocation invocation(String arguments) {
        BotMessageContext context = BotMessageContext.of(BotPlatform.ONEBOT, BotMessageScope.GROUP, "10001", "20001",
            "30001", "40001", "wk " + arguments, "wk " + arguments, null);
        return new CommandInvocation(context, "wiki", "wk", arguments);
    }

}
