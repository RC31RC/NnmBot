package com.nnm.bot.admin.repository.bot.command;

import com.nnm.bot.admin.pojo.entity.bot.command.BotTemplateTheme;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/** 维护群组可用的图片主题。 */
public interface BotTemplateThemeRepository extends JpaRepository<BotTemplateTheme, Long> {

    /**
     * 查找机器人模板主题，并按标识升序排序。
     *
     * @return 匹配到的机器人模板主题列表
     */
    List<BotTemplateTheme> findAllByOrderByIdAsc();

    /** 为主题内的模板分配串行化判重及写入。 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select theme from BotTemplateTheme theme where theme.id = :id")
    Optional<BotTemplateTheme> lockById(long id);
}
