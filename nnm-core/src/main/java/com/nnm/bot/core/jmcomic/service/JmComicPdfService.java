package com.nnm.bot.core.jmcomic.service;

import com.nnm.bot.core.jmcomic.model.JmComicPageFileDTO;
import java.io.IOException;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;

/** 将已落盘的图片压缩后按页序写入 PDF。 */
public interface JmComicPdfService {

    /**
     * 按调用方提供的页序追加图片。
     *
     * @param document 当前作品的目标 PDF
     * @param imageFiles 已按页码排列的本地图片
     * @throws IOException 读取图片或写入页面失败
     */
    void appendPages(PDDocument document, List<JmComicPageFileDTO> imageFiles) throws IOException;

    /**
     * 将上游 PDF 裁剪框内的原始内容按阅读顺序拼成一页。
     *
     * @param document 目标 PDF
     * @param chapter 已校验页数的上游 PDF
     * @throws IOException 读取源页面或写入连续画布失败
     */
    void appendChapter(PDDocument document, PDDocument chapter) throws IOException;
}
