package com.nnm.bot.admin.repository.bot.command;

import com.nnm.bot.admin.pojo.dto.bot.command.BotTemplateThemeDTO;
import com.nnm.bot.admin.pojo.entity.bot.command.BotTemplateTheme;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/** 维护群组可用的图片主题。 */
public interface BotTemplateThemeRepository extends JpaRepository<BotTemplateTheme, Long> {

    /** 返回主题摘要及其配置群组数，按主题标识排序。 */
    @Query("""
        select new com.nnm.bot.admin.pojo.dto.bot.command.BotTemplateThemeDTO(
          theme.id, theme.name, theme.description,
          case when theme.id = :defaultThemeId then true else false end, count(botGroup))
        from BotTemplateTheme theme
        left join BotGroup botGroup on botGroup.templateThemeId = theme.id
        group by theme.id, theme.name, theme.description
        order by theme.id
        """)
    List<BotTemplateThemeDTO> findThemeSummaries(long defaultThemeId);

    /** 串行化主题、模板及群组主题分配的写入。 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select theme from BotTemplateTheme theme where theme.id = :id")
    Optional<BotTemplateTheme> lockById(long id);
}
