package com.nnm.bot.admin.repository.bot.command;

import com.nnm.bot.admin.pojo.entity.bot.command.BotCommandTemplate;
import com.nnm.bot.core.plugin.api.CommandTemplateDTO;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** 查询与维护主题下的命令场景模板。 */
public interface BotCommandTemplateRepository extends JpaRepository<BotCommandTemplate, Long> {

    /**
     * 查找机器人命令模板，并按主题标识升序、模板编码升序排序。
     *
     * @return 匹配到的机器人命令模板列表
     */
    List<BotCommandTemplate> findAllByOrderByThemeIdAscTemplateCodeAsc();

    /** 先确定所属主题，锁定主题后再读取模板状态。 */
    @Query("select template.themeId from BotCommandTemplate template where template.id = :id")
    Optional<Long> findThemeIdById(long id);

    /** 检查目标主题是否缺少原主题已启用的命令场景。 */
    @Query("""
        select count(originalTemplate) > 0 from BotCommandTemplate originalTemplate
        where originalTemplate.themeId = :themeId and originalTemplate.enabled = true and not exists (
          select replacementTemplate.id from BotCommandTemplate replacementTemplate
          where replacementTemplate.themeId = :replacementThemeId and replacementTemplate.enabled = true
            and replacementTemplate.commandId = originalTemplate.commandId
            and replacementTemplate.scene = originalTemplate.scene
        )
        """)
    boolean hasUncoveredActiveScenes(long themeId, long replacementThemeId);

    /** 群组迁换完成后清理原主题下的全部模板。 */
    @Modifying
    @Query("delete from BotCommandTemplate template where template.themeId = :themeId")
    void deleteForTheme(long themeId);

    /**
     * 检查是否存在包含编码。
     *
     * @param themeId 主题标识
     * @param code 目标机器人命令模板的编码
     * @param exceptId {@code except}标识
     * @return 检查通过时返回 true
     */
    @Query("""
        select count(template) > 0 from BotCommandTemplate template
        where template.themeId = :themeId and lower(template.templateCode) = :code and template.id <> :exceptId
        """)
    boolean existsWithCode(long themeId, String code, long exceptId);

    /**
     * 检查是否存在包含有效场景。
     *
     * @param themeId 主题标识
     * @param commandId 命令标识
     * @param scene 场景
     * @param exceptId {@code except}标识
     * @return 检查通过时返回 true
     */
    @Query("""
        select count(template) > 0 from BotCommandTemplate template
        where template.themeId = :themeId and template.commandId = :commandId and template.scene = :scene
          and template.enabled = true and template.id <> :exceptId
        """)
    boolean existsWithActiveScene(long themeId, long commandId, String scene, long exceptId);

    /**
     * 查找有效。
     *
     * @param themeId 主题标识
     * @param commandCode 命令编码
     * @param scene 场景
     * @return 匹配到的结果，找不到时为空
     */
    @Query("""
        select new com.nnm.bot.core.plugin.api.CommandTemplateDTO(template.templateCode, template.htmlContent)
        from BotCommandTemplate template, BotCommand command
        where template.themeId = :themeId and template.scene = :scene and template.enabled = true
          and command.id = template.commandId and command.code = :commandCode
        """)
    Optional<CommandTemplateDTO> findActive(long themeId, String commandCode, String scene);

    /** 查询逻辑群组当前绑定主题的启用模板。 */
    @Query("""
        select new com.nnm.bot.core.plugin.api.CommandTemplateDTO(template.templateCode, template.htmlContent)
        from BotGroup botGroup
        join BotCommandTemplate template on template.themeId = botGroup.templateThemeId
        join BotCommand command on command.id = template.commandId
        where botGroup.id = :groupId and template.scene = :scene and template.enabled = true
          and command.code = :commandCode
        """)
    Optional<CommandTemplateDTO> findActiveForGroup(long groupId, String commandCode, String scene);
}
