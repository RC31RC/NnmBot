package com.nnm.bot.admin.repository.bot.command;

import com.nnm.bot.admin.pojo.entity.bot.command.BotCommandTemplate;
import com.nnm.bot.core.plugin.api.CommandTemplateDTO;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** 查询与维护主题下的命令场景模板。 */
public interface BotCommandTemplateRepository extends JpaRepository<BotCommandTemplate, Long> {

    List<BotCommandTemplate> findAllByOrderByThemeIdAscTemplateCodeAsc();

    @Query("""
        select count(template) > 0 from BotCommandTemplate template
        where template.themeId = :themeId and lower(template.templateCode) = :code and template.id <> :exceptId
        """)
    boolean existsWithCode(long themeId, String code, long exceptId);

    @Query("""
        select count(template) > 0 from BotCommandTemplate template
        where template.themeId = :themeId and template.commandId = :commandId and template.scene = :scene
          and template.enabled = true and template.id <> :exceptId
        """)
    boolean existsWithActiveScene(long themeId, long commandId, String scene, long exceptId);

    @Query("""
        select new com.nnm.bot.core.plugin.api.CommandTemplateDTO(template.templateCode, template.htmlContent)
        from BotCommandTemplate template, BotCommand command
        where template.themeId = :themeId and template.scene = :scene and template.enabled = true
          and command.id = template.commandId and command.code = :commandCode
        """)
    Optional<CommandTemplateDTO> findActive(long themeId, String commandCode, String scene);
}
