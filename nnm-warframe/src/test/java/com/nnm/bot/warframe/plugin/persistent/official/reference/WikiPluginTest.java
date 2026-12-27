package com.nnm.bot.warframe.plugin.persistent.official.reference;

import com.nnm.bot.core.messaging.constant.BotMessageScope;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeWikiPageDTO;
import com.nnm.bot.core.plugin.api.ReplyAction;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeWikiSearchService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WikiPluginTest {

    @Mock
    private WarframeWikiSearchService wikiSearch;
    @InjectMocks
    private WikiPlugin plugin;

    @Test
    void returnsOnlyArticleButtonsWithOneCandidatePerRow() {
        when(wikiSearch.search("候选"))
            .thenReturn(List.of(new WarframeWikiPageDTO("Excalibur/Prime"), new WarframeWikiPageDTO("行动代号：雪藏的恩怨")));

        CommandResult result = plugin.handle(invocation("候选"), plugin.parse(invocation("候选")));

        assertThat(result.blocks()).hasExactlyElementsOfTypes(ReplyBlock.Text.class, ReplyBlock.Actions.class);
        ReplyBlock.Actions links = (ReplyBlock.Actions)result.blocks().getLast();
        assertThat(links.columns()).isOne();
        assertThat(links.items()).containsExactly(
            new ReplyAction.Link("Excalibur/Prime", "https://warframe.huijiwiki.com/wiki/Excalibur/Prime", true),
            new ReplyAction.Link("行动代号：雪藏的恩怨",
                "https://warframe.huijiwiki.com/wiki/%E8%A1%8C%E5%8A%A8%E4%BB%A3%E5%8F%B7%EF%BC%9A%E9%9B%AA%E8%97%8F%E7%9A%84%E6%81%A9%E6%80%A8",
                true));
        assertThat(result.successful()).isTrue();
    }

    @Test
    void pagesAtFiveButtonsAndKeepsTheRequestedCandidateFirst() {
        when(wikiSearch.search("候选")).thenReturn(List.of(new WarframeWikiPageDTO("Forma"),
            new WarframeWikiPageDTO("Umbra Forma"), new WarframeWikiPageDTO("Excalibur"),
            new WarframeWikiPageDTO("Excalibur/Prime"), new WarframeWikiPageDTO("Excalibur/Umbra"),
            new WarframeWikiPageDTO("Dante"), new WarframeWikiPageDTO("夜枭（武器）")));

        CommandResult first = plugin.handle(invocation("候选"), plugin.parse(invocation("候选")));
        assertThat(((ReplyBlock.Text)first.blocks().getFirst()).content()).contains("第 1–5 项，共 7 项", "wk 候选 6");
        ReplyBlock.Actions firstBlock = (ReplyBlock.Actions)first.blocks().getLast();
        assertThat(firstBlock.columns()).isOne();
        assertThat(firstBlock.items()).hasSize(5);

        CommandResult next = plugin.handle(invocation("候选 7"), plugin.parse(invocation("候选 7")));
        assertThat(((ReplyBlock.Text)next.blocks().getFirst()).content()).contains("第 6–7 项，共 7 项");
        ReplyBlock.Actions nextBlock = (ReplyBlock.Actions)next.blocks().getLast();
        assertThat(nextBlock.items()).extracting(ReplyAction::label).containsExactly("夜枭（武器）", "Dante");
    }

    @Test
    void sendsBatteryArticleUrlForTheLocalizedSearchName() {
        when(wikiSearch.search("奥罗金电池")).thenReturn(List.of(new WarframeWikiPageDTO("Orokin电池")));

        CommandResult result = plugin.handle(invocation("奥罗金电池"), plugin.parse(invocation("奥罗金电池")));

        ReplyBlock.Actions block = (ReplyBlock.Actions)result.blocks().getLast();
        assertThat(block.items()).containsExactly(
            new ReplyAction.Link("Orokin电池", "https://warframe.huijiwiki.com/wiki/Orokin%E7%94%B5%E6%B1%A0", true));
    }

    /** 标题本身可以以独立的数字结尾，另加序号时只取最后一个数字。 */
    @Test
    void preservesConfirmedTitlesWithTrailingNumber() {
        when(wikiSearch.findExactTitles("Update 43")).thenReturn(List.of("Update 43"));
        when(wikiSearch.search("Update 43"))
            .thenReturn(List.of(new WarframeWikiPageDTO("Update 43"), new WarframeWikiPageDTO("Update 43/Hotfix")));
        CommandInvocation commandInvocation = invocation("Update 43");
        CommandResult first = plugin.handle(commandInvocation, plugin.parse(commandInvocation));
        assertThat(((ReplyBlock.Actions)first.blocks().getLast()).items().getFirst())
            .isEqualTo(new ReplyAction.Link("Update 43", "https://warframe.huijiwiki.com/wiki/Update%2043", true));

        CommandInvocation selection = invocation("Update 43 2");
        CommandResult second = plugin.handle(selection, plugin.parse(selection));
        assertThat(((ReplyBlock.Actions)second.blocks().getLast()).items().getFirst()).isEqualTo(
            new ReplyAction.Link("Update 43/Hotfix", "https://warframe.huijiwiki.com/wiki/Update%2043/Hotfix", true));
    }

    @Test
    void rejectsAnInvalidCandidateNumber() {
        when(wikiSearch.search("暗影福马")).thenReturn(List.of(new WarframeWikiPageDTO("Umbra Forma")));

        assertThat(plugin.handle(invocation("暗影福马 2"), plugin.parse(invocation("暗影福马 2")))).isNull();
    }

    @Test
    void rejectsUnmatchedInputWithoutMakingAUrl() {
        when(wikiSearch.search("未知物品")).thenReturn(List.of());

        assertThat(plugin.handle(invocation("未知物品"), plugin.parse(invocation("未知物品")))).isNull();
    }

    private static CommandInvocation invocation(String arguments) {
        BotMessageContext context = BotMessageContext.of(BotPlatform.ONEBOT, BotMessageScope.GROUP, "10001", "20001",
            "30001", "40001", "wk " + arguments, "wk " + arguments, null);
        return new CommandInvocation(context, "wiki", "wk", arguments);
    }

}
