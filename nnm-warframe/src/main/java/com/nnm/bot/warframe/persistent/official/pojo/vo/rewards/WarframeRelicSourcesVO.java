package com.nnm.bot.warframe.persistent.official.pojo.vo.rewards;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.nnm.bot.core.plugin.annotation.CommandTextInline;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.WarframeRelicSourceDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.WarframeRelicSourcesDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.WarframeRelicSourcesDTO.PartDTO;
import java.util.ArrayList;
import java.util.List;

/** 同一份按部件反查的结果供图片、文字和 MCP 使用，不混入其他奖励或内部路径。 */
public record WarframeRelicSourcesVO(@JsonPropertyDescription("查询") String query,
    @JsonPropertyDescription("匹配目标") String target, @JsonPropertyDescription("部件及遗物来源") List<PartVO> parts,
    @JsonPropertyDescription("分页") String pagination) {

    private static final int MAX_PARTS = 8;
    private static final int MAX_SOURCES = 36;

    /** 部件名来自官方奖励，图标仅用于展示。 */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record PartVO(@JsonPropertyDescription("部件") String rewardName,
        @JsonPropertyDescription("图标") String iconUrl, @JsonPropertyDescription("所属遗物") List<SourceVO> relics) {
    }

    /** 入库时间缺失时不推断该遗物当前可刷。 */
    @CommandTextInline
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record SourceVO(@JsonPropertyDescription("遗物") String relicName,
        @JsonPropertyDescription("稀有度") String rarity, @JsonPropertyDescription("已入库") Boolean vaulted) {
    }

    /** 优先整组分页，单个物品来源特别多时分段。只组装当前页，避免把宽泛查询全部发送给模型。 */
    public static WarframeRelicSourcesVO page(String query, WarframeRelicSourcesDTO sources, int requestedPage) {
        List<PartVO> selected = new ArrayList<>();
        int page = 1;
        int count = 0;
        int groups = 0;
        for (PartDTO part : sources.parts()) {
            int size = part.sources().size();
            for (int start = 0; start < size; start += MAX_SOURCES) {
                int end = Math.min(start + MAX_SOURCES, size);
                if (count + end - start > MAX_SOURCES || groups == MAX_PARTS) {
                    page++;
                    count = 0;
                    groups = 0;
                }
                if (page == requestedPage) {
                    List<SourceVO> relics =
                        part.sources().subList(start, end).stream().map(WarframeRelicSourcesVO::source).toList();
                    selected.add(new PartVO(part.rewardName(), part.iconUrl(), relics));
                }
                count += end - start;
                groups++;
            }
        }
        String pagination =
            requestedPage + "/" + page + " 页 · " + sources.parts().size() + " 种奖励 · " + sources.relicCount() + " 枚遗物";
        return new WarframeRelicSourcesVO(query, sources.target(), List.copyOf(selected), pagination);
    }

    /** 仅保留该遗物中当前部件的稀有度。 */
    private static SourceVO source(WarframeRelicSourceDTO row) {
        return new SourceVO(row.relicName(), WarframeRelicVO.rarityName(row.rarity()),
            row.vaultedAt() == null ? null : Boolean.TRUE);
    }
}
