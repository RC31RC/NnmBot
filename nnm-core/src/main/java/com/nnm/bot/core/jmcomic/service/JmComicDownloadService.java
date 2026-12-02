package com.nnm.bot.core.jmcomic.service;

import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.jmcomic.model.JmComicAlbumDTO;
import com.nnm.bot.core.jmcomic.model.JmComicDocument;
import com.nnm.bot.core.jmcomic.model.JmComicDownloadLinkVO;

/** 查询 JM 作品目录，下载作品或其中一章。 */
public interface JmComicDownloadService {

    /**
     * 查询专辑及按阅读顺序排列的章节名称。
     *
     * @param albumId 上游作品标识
     * @return 专辑与按上游顺序排列的章节
     */
    JmComicAlbumDTO findAlbum(String albumId);

    /**
     * 复用或生成分章节的整部 ZIP，并签发临时下载地址。
     *
     * @param albumId 上游作品标识
     * @param traceId 命令日志关联标识
     * @return 整部 ZIP 的下载链接
     * @throws BusinessException 编号有误、下载失败或无法生成下载链接
     */
    JmComicDownloadLinkVO downloadAlbum(String albumId, String traceId);

    /**
     * 将目录中的章节序号转为上游 ID，下载该章并交付 PDF。
     *
     * @param albumId 上游作品标识
     * @param chapterNumber 从 1 开始的阅读顺序
     * @param traceId 命令日志关联标识
     * @return 文件及当前调用负责清理的目录
     * @throws BusinessException 编号有误、章节超出目录范围或下载失败
     */
    JmComicDocument downloadChapter(String albumId, int chapterNumber, String traceId);
}
