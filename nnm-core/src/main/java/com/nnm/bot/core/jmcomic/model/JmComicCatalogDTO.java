package com.nnm.bot.core.jmcomic.model;

import java.util.List;

/** JM 客户端供业务查询使用的目录和详情投影。 */
public final class JmComicCatalogDTO {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private JmComicCatalogDTO() {}

    /** 漫画搜索和推荐的摘要。按编号直达时上游可能只返回编号。 */
    public record ComicDTO(String id, String title) {
    }

    /** 分类与子分类，slug 用于筛选漫画列表。 */
    public record CategoryDTO(String id, String name, String slug, List<CategoryDTO> children) {
    }

    /** 小说列表中的作品摘要。 */
    public record NovelDTO(String id, String title, String author) {
    }

    /** 小说资料及上游列出的章节。 */
    public record NovelDetailDTO(NovelDTO novel, String description, List<NovelSectionDTO> chapters) {
    }

    /** 小说目录中一章的编号、标题与顺序。 */
    public record NovelSectionDTO(String id, String title, int order) {
    }

    /** 小说章节。正文可能含上游 HTML，供调用方在展示边界处理。 */
    public record NovelChapterDTO(String id, String novelId, String title, String content) {
    }

    /** 创作者列表中的作者。 */
    public record CreatorDTO(String id, String name) {
    }

    /** 创作者作品的编号、标题及作者名。 */
    public record CreatorWorkDTO(String id, String title, String author) {
    }

    /** 创作者作品详情及关联作品。 */
    public record CreatorWorkDetailDTO(CreatorWorkDTO work, String publishedDate, List<CreatorWorkDTO> related) {
    }
}
