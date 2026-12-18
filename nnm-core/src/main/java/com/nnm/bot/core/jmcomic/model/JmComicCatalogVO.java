package com.nnm.bot.core.jmcomic.model;

import cn.hutool.core.util.StrUtil;
import com.ibm.icu.text.Transliterator;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.jmcomic.constant.JmComicErrorCode;
import java.util.List;
import java.util.stream.IntStream;

/** 章节目录的一页，章节序号对应整部作品的阅读顺序。 */
public record JmComicCatalogVO(String albumId, String title, List<ChapterVO> chapters, int page, int totalPages,
    int chapterCount) {
    /** 三列各六个章节，长标题也有空间完整换行。 */
    private static final int CHAPTERS_PER_PAGE = 18;

    /**
     * 将按阅读顺序排列的目录转为可独立渲染的一页。
     *
     * @param album 已核对作品身份的上游目录
     * @param page 从 1 开始的目录页码
     * @return 本页章节及翻页所需的总数
     */
    public static JmComicCatalogVO from(JmComicAlbumDTO album, int page) {
        int chapterCount = album.chapters().size();
        int totalPages = Math.ceilDiv(chapterCount, CHAPTERS_PER_PAGE);
        BusinessAssert.isTrue(page >= 1 && page <= totalPages, JmComicErrorCode.CATALOG_PAGE_OUT_OF_RANGE);
        int start = (page - 1) * CHAPTERS_PER_PAGE;
        int end = Math.min(start + CHAPTERS_PER_PAGE, chapterCount);
        Transliterator simplified = Transliterator.getInstance("Traditional-Simplified");
        List<ChapterVO> chapters = IntStream.range(start, end)
            .mapToObj(index -> new ChapterVO(index + 1, displayTitle(album.chapters().get(index).title(), simplified)))
            .toList();
        return new JmComicCatalogVO(album.id(), displayTitle(album.title(), simplified), chapters, page, totalPages,
            chapterCount);
    }

    /**
     * 整理展示用的标题。
     *
     * @param title 标题
     * @param simplified {@code simplified}
     * @return 展示标题文本
     */
    private static String displayTitle(String title, Transliterator simplified) {
        String cleaned = StrUtil.trimToEmpty(title).replaceAll("\\p{Cntrl}", " ").strip();
        if (StrUtil.isBlank(cleaned)) {
            return "名称暂缺";
        }
        String text = simplified.transliterate(cleaned);
        int length = text.codePointCount(0, text.length());
        return length <= 120 ? text : text.substring(0, text.offsetByCodePoints(0, 119)) + "…";
    }

    /** 章节序号与可见标题。 */
    public record ChapterVO(int number, String title) {
    }
}
