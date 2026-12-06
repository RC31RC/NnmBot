package com.nnm.bot.core.jmcomic.model;

import cn.hutool.core.util.StrUtil;
import com.ibm.icu.text.Transliterator;
import java.util.List;
import java.util.stream.IntStream;

/** 面向消息图片的章节目录，显示序号与简体中文标题。 */
public record JmComicCatalogVO(String albumId, String title, List<ChapterVO> chapters, int pageHeight) {

    /**
     * 将按阅读顺序排列的目录转换为图片渲染数据。
     *
     * @param album 已核对作品身份的上游目录
     * @return 含章节显示顺序与 PDF 渲染页面高度的目录
     */
    public static JmComicCatalogVO from(JmComicAlbumDTO album) {
        Transliterator simplified = Transliterator.getInstance("Traditional-Simplified");
        List<ChapterVO> chapters = IntStream.range(0, album.chapters().size())
            .mapToObj(index -> new ChapterVO(index + 1, displayTitle(album.chapters().get(index).title(), simplified)))
            .toList();
        // PDF 图片引擎只截取第一页，按表格行高及可能的长标题换行预留高度。
        int pageHeight = 230 + chapters.stream().mapToInt(ChapterVO::rowHeight).sum();
        return new JmComicCatalogVO(album.id(), displayTitle(album.title(), simplified), chapters, pageHeight);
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
        /**
         * 计算或读取行高。
         *
         * @return 行高
         */
        private int rowHeight() {
            return 36 + 24 * ((title.codePointCount(0, title.length()) - 1) / 20);
        }
    }
}
