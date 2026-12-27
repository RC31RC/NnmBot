package com.nnm.bot.admin.service.bot.command.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.admin.constant.bot.BotManagementErrorCode;
import com.nnm.bot.admin.pojo.dto.bot.command.BotTemplateDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotTemplateSaveDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotTemplateThemeDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotTemplateThemeSaveDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotTemplateThemeTemplatesDTO;
import com.nnm.bot.admin.pojo.entity.bot.command.BotCommand;
import com.nnm.bot.admin.pojo.entity.bot.command.BotCommandTemplate;
import com.nnm.bot.admin.pojo.entity.bot.command.BotTemplateTheme;
import com.nnm.bot.admin.repository.bot.command.BotCommandRepository;
import com.nnm.bot.admin.repository.bot.command.BotCommandTemplateRepository;
import com.nnm.bot.admin.repository.bot.command.BotTemplateThemeRepository;
import com.nnm.bot.admin.service.bot.command.BotTemplateManagementService;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.channel.topology.BotTopologyInvalidator;
import com.nnm.bot.core.group.domain.BotGroup;
import com.nnm.bot.core.group.service.BotGroupService;
import com.nnm.bot.core.plugin.constant.CommandTemplateConstants;
import com.nnm.bot.core.plugin.registry.CommandRegistry;
import jakarta.annotation.Resource;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 管理主题和场景模板。编辑提交后仅刷新发生变化的主题。 */
@Service
public class BotTemplateManagementServiceImpl implements BotTemplateManagementService {

    @Resource
    private BotCommandTemplateRepository botCommandTemplateRepository;
    @Resource
    private BotTemplateThemeRepository botTemplateThemeRepository;
    @Resource
    private BotCommandRepository botCommandRepository;
    @Resource
    private CommandRegistry commandRegistry;
    /** 迁移主题绑定并与群组拓扑写入保持串行。 */
    @Resource
    private BotGroupService botGroupService;
    /** 群组主题发生变更后通知各实例重新读取路由。 */
    @Resource
    private BotTopologyInvalidator botTopologyInvalidator;

    /**
     * 返回符合当前条件的{@code themes}集合。
     *
     * @return 匹配到的机器人模板主题DTO列表
     */
    @Override
    public List<BotTemplateThemeDTO> themes() {
        return botTemplateThemeRepository.findThemeSummaries(CommandTemplateConstants.DEFAULT_THEME_ID);
    }

    /**
     * 创建主题。
     *
     * @param botTemplateThemeSave 机器人模板主题保存
     * @return 创建主题
     */
    @Override
    @Transactional
    public long createTheme(BotTemplateThemeSaveDTO botTemplateThemeSave) {
        BotTemplateTheme theme = new BotTemplateTheme();
        applyTheme(theme, botTemplateThemeSave);
        return botTemplateThemeRepository.save(theme).getId();
    }

    /**
     * 更新主题。
     *
     * @param id 目标机器人模板管理的标识
     * @param botTemplateThemeSaveDTO 业务输入中的机器人模板主题保存
     */
    @Override
    @Transactional
    public void updateTheme(long id, BotTemplateThemeSaveDTO botTemplateThemeSaveDTO) {
        BotTemplateTheme theme = requireTheme(id);
        applyTheme(theme, botTemplateThemeSaveDTO);
    }

    /** {@inheritDoc} 先锁主题后锁群组，覆盖并发分配和跨主题删除。 */
    @Override
    @Transactional
    public void deleteTheme(long id, long replacementThemeId) {
        BusinessAssert.isTrue(id != CommandTemplateConstants.DEFAULT_THEME_ID,
            BotManagementErrorCode.TEMPLATE_DEFAULT_THEME_DELETE_FORBIDDEN);
        BusinessAssert.isTrue(id != replacementThemeId, BotManagementErrorCode.TEMPLATE_THEME_REPLACEMENT_INVALID);
        BotTemplateTheme firstTheme = requireTheme(Math.min(id, replacementThemeId));
        BotTemplateTheme secondTheme = requireTheme(Math.max(id, replacementThemeId));
        BotTemplateTheme sourceTheme = id < replacementThemeId ? firstTheme : secondTheme;
        List<BotGroup> affectedGroups =
            botGroupService.lockTopology().stream().filter(group -> group.getTemplateThemeId() == id).toList();
        if (!affectedGroups.isEmpty()) {
            BusinessAssert.isFalse(botCommandTemplateRepository.hasUncoveredActiveScenes(id, replacementThemeId),
                BotManagementErrorCode.TEMPLATE_THEME_REPLACEMENT_INCOMPLETE);
            affectedGroups.forEach(group -> group.setTemplateThemeId(replacementThemeId));
            botGroupService.flushThemeChanges();
            botTopologyInvalidator.invalidateAfterCommit();
        }
        botTopologyInvalidator.invalidateTemplatesAfterCommit(id);
        botCommandTemplateRepository.deleteForTheme(id);
        botTemplateThemeRepository.delete(sourceTheme);
    }

    /**
     * list机器人模板管理。
     *
     * @return 匹配到的机器人模板主题{@code Templates}DTO列表
     */
    @Override
    public List<BotTemplateThemeTemplatesDTO> list() {
        List<BotTemplateThemeDTO> themes = themes();
        Map<Long,
            List<BotTemplateDTO>> templates = botCommandTemplateRepository.findAllByOrderByThemeIdAscTemplateCodeAsc()
                .stream()
                .map(template -> new BotTemplateDTO(template.getId(), template.getThemeId(), template.getTemplateCode(),
                    template.getName(), template.getCommandId(), template.getScene(), template.getHtmlContent(),
                    template.isEnabled(), template.getCreatedAt(), template.getUpdatedAt()))
                .collect(Collectors.groupingBy(BotTemplateDTO::themeId));
        return themes.stream()
            .map(theme -> new BotTemplateThemeTemplatesDTO(theme, templates.getOrDefault(theme.id(), List.of())))
            .toList();
    }

    /**
     * 创建机器人模板管理。
     *
     * @param botTemplateSave 机器人模板保存
     * @return 创建
     */
    @Override
    @Transactional
    public long create(BotTemplateSaveDTO botTemplateSave) {
        requireTheme(botTemplateSave.themeId());
        BotCommandTemplate template = new BotCommandTemplate();
        template.setThemeId(botTemplateSave.themeId());
        applyTemplate(template, botTemplateSave);
        long id = botCommandTemplateRepository.save(template).getId();
        botTopologyInvalidator.invalidateTemplatesAfterCommit(template.getThemeId());
        return id;
    }

    /**
     * 更新机器人模板管理。
     *
     * @param id 目标机器人模板管理的标识
     * @param botTemplateSaveDTO 业务输入中的机器人模板保存
     */
    @Override
    @Transactional
    public void update(long id, BotTemplateSaveDTO botTemplateSaveDTO) {
        requireTheme(botTemplateSaveDTO.themeId());
        BotCommandTemplate template = template(id);
        BusinessAssert.isTrue(template.getThemeId() == botTemplateSaveDTO.themeId(),
            BotManagementErrorCode.TEMPLATE_THEME_MISMATCH);
        applyTemplate(template, botTemplateSaveDTO);
        botTopologyInvalidator.invalidateTemplatesAfterCommit(template.getThemeId());
    }

    /**
     * 删除模板，必要时先原子切换命令场景。默认主题还服务于私聊等未绑定群组的回复。
     *
     * @param id 目标机器人模板管理的标识
     * @param replacementTemplateId 同一主题和命令场景的停用模板，未指定时为 null
     */
    @Override
    @Transactional
    public void delete(long id, Long replacementTemplateId) {
        long themeId = botCommandTemplateRepository.findThemeIdById(id)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.TEMPLATE_NOT_FOUND));
        requireTheme(themeId);
        BotCommandTemplate template = template(id);
        if (replacementTemplateId == null) {
            BusinessAssert.isFalse(
                template.isEnabled()
                    && (themeId == CommandTemplateConstants.DEFAULT_THEME_ID || botGroupService.usesTheme(themeId)),
                BotManagementErrorCode.TEMPLATE_REPLACEMENT_REQUIRED);
        } else {
            replaceScene(template, replacementTemplateId);
        }
        botCommandTemplateRepository.delete(template);
        botTopologyInvalidator.invalidateTemplatesAfterCommit(themeId);
    }

    /** 在同一事务内让替换模板接管唯一启用场景。 */
    private void replaceScene(BotCommandTemplate botCommandTemplate, long replacementTemplateId) {
        BotCommandTemplate replacement = template(replacementTemplateId);
        BusinessAssert.isTrue(
            botCommandTemplate.isEnabled() && !replacement.isEnabled()
                && replacement.getThemeId() == botCommandTemplate.getThemeId()
                && Objects.equals(replacement.getCommandId(), botCommandTemplate.getCommandId())
                && Objects.equals(replacement.getScene(), botCommandTemplate.getScene()),
            BotManagementErrorCode.TEMPLATE_REPLACEMENT_INVALID);
        // 同一场景只允许一个启用模板，先释放唯一约束，再切换，最后清理原记录。
        botCommandTemplate.setEnabled(false);
        botCommandTemplateRepository.flush();
        replacement.setEnabled(true);
        botCommandTemplateRepository.flush();
    }

    /**
     * 返回模板。
     *
     * @param id 目标机器人模板管理的标识
     * @return 机器人命令模板
     */
    private BotCommandTemplate template(long id) {
        return botCommandTemplateRepository.findById(id)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.TEMPLATE_NOT_FOUND));
    }

    /**
     * 校验必需的主题。
     *
     * @param id 目标机器人模板管理的标识
     * @return 机器人模板主题
     */
    private BotTemplateTheme requireTheme(long id) {
        return botTemplateThemeRepository.lockById(id)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.TEMPLATE_THEME_NOT_FOUND));
    }

    /**
     * 应用主题。
     *
     * @param theme 主题
     * @param botTemplateThemeSaveDTO 业务输入中的机器人模板主题保存
     */
    private void applyTheme(BotTemplateTheme theme, BotTemplateThemeSaveDTO botTemplateThemeSaveDTO) {
        theme.setName(botTemplateThemeSaveDTO.name().trim());
        theme.setDescription(
            botTemplateThemeSaveDTO.description() == null ? "" : botTemplateThemeSaveDTO.description().trim());
    }

    /**
     * 应用模板。
     *
     * @param botCommandTemplate 模板
     * @param botTemplateSaveDTO 业务输入中的机器人模板保存
     */
    private void applyTemplate(BotCommandTemplate botCommandTemplate, BotTemplateSaveDTO botTemplateSaveDTO) {
        String scene = CharSequenceUtil.isBlank(botTemplateSaveDTO.scene()) ? null : botTemplateSaveDTO.scene().trim();
        validateScene(botTemplateSaveDTO.commandId(), scene);
        BusinessAssert.isTrue(!CharSequenceUtil.isBlank(botTemplateSaveDTO.htmlContent()),
            BotManagementErrorCode.HTML_TEMPLATE_REQUIRED);
        String code = botTemplateSaveDTO.templateCode().trim().toLowerCase(Locale.ROOT);
        long exceptId = Objects.requireNonNullElse(botCommandTemplate.getId(), 0L);
        BusinessAssert.isTrue(
            !botCommandTemplateRepository.existsWithCode(botCommandTemplate.getThemeId(), code, exceptId),
            BotManagementErrorCode.TEMPLATE_CODE_CONFLICT);
        boolean enabled = botTemplateSaveDTO.enabled() && scene != null;
        if (enabled) {
            BusinessAssert
                .isTrue(
                    !botCommandTemplateRepository.existsWithActiveScene(botCommandTemplate.getThemeId(),
                        botTemplateSaveDTO.commandId(), scene, exceptId),
                    BotManagementErrorCode.TEMPLATE_SCENE_CONFLICT);
        }
        botCommandTemplate.setTemplateCode(code);
        botCommandTemplate.setName(botTemplateSaveDTO.name().trim());
        botCommandTemplate.setCommandId(botTemplateSaveDTO.commandId());
        botCommandTemplate.setScene(scene);
        botCommandTemplate.setHtmlContent(botTemplateSaveDTO.htmlContent());
        botCommandTemplate.setEnabled(enabled);
    }

    /**
     * 校验场景。
     *
     * @param commandId 命令标识
     * @param scene 场景
     */
    private void validateScene(Long commandId, String scene) {
        if (commandId == null && scene == null)
            return;
        BusinessAssert.notNull(commandId, BotManagementErrorCode.TEMPLATE_SCENE_INVALID);
        BotCommand botCommand = botCommandRepository.findById(commandId)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.TEMPLATE_COMMAND_NOT_FOUND));
        boolean declared = scene != null && commandRegistry.templateScenes(botCommand.getCode()).stream()
            .anyMatch(candidate -> candidate.code().equals(scene));
        BusinessAssert.isTrue(declared, BotManagementErrorCode.TEMPLATE_SCENE_INVALID);
    }
}
