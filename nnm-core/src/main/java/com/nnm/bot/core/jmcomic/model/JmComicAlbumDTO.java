package com.nnm.bot.core.jmcomic.model;

import cn.hutool.core.collection.CollUtil;
import java.util.List;

/** JM 专辑及上游公布的独立章节标识。 */
public record JmComicAlbumDTO(String id, String title, List<ChapterDTO> chapters) {

    /**
     * 构造JM作品DTO并初始化随结果传递的数据。
     *
     * @param id 当前业务对象的唯一标识
     * @param title 标题
     * @param chapters {@code chapters}
     */
    public JmComicAlbumDTO {
        // 单章作品可能没有 series，目录展示和第 1 章下载使用同一个默认条目。
        chapters = CollUtil.isEmpty(chapters) ? List.of(new ChapterDTO(id, title, 1)) : List.copyOf(chapters);
    }

    /**
     * 返回上游顺序中的章节编号。上游单章作品未单列章节时，作品号同时用于下载该章。
     *
     * @return 可用于逐章请求的编号
     */
    public List<String> chapterIds() {
        return chapters.stream().map(ChapterDTO::id).toList();
    }

    /** 章节 ID 与在专辑中的顺序。 */
    public record ChapterDTO(String id, String title, int order) {
    }
}
