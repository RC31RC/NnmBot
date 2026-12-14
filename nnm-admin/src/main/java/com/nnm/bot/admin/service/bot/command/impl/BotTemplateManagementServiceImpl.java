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
import com.nnm.bot.core.group.repository.BotGroupRepository;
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

/** 管理主题和场景模板。投递时按主题实时查询，编辑提交后即可生效。 */
@Service
public class BotTemplateManagementServiceImpl implements BotTemplateManagementService {

    @Resource
    private BotCommandTemplateRepository templateRepository;
    @Resource
    private BotTemplateThemeRepository themeRepository;
    @Resource
    private BotCommandRepository commandRepository;
    @Resource
    private CommandRegistry commandRegistry;
    /** 迁移主题绑定并与群组拓扑写入保持串行。 */
    @Resource
    private BotGroupRepository groupRepository;
    /** 群组主题发生变更后通知各实例重新读取路由。 */
    @Resource
    private BotTopologyInvalidator topologyInvalidator;

    /**
     * 返回符合当前条件的{@code themes}集合。
     *
     * @return 匹配到的机器人模板主题DTO列表
     */
    @Override
    public List<BotTemplateThemeDTO> themes() {
        return themeRepository.findThemeSummaries(CommandTemplateConstants.DEFAULT_THEME_ID);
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
        return themeRepository.save(theme).getId();
    }

    /**
     * 更新主题。
     *
     * @param id 目标机器人模板管理的标识
     * @param request 业务输入中的机器人模板主题保存
     */
    @Override
    @Transactional
    public void updateTheme(long id, BotTemplateThemeSaveDTO request) {
        BotTemplateTheme theme = requireTheme(id);
        applyTheme(theme, request);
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
        List<BotGroup> affectedGroups = groupRepository.lockTopology().stream()
            .filter(group -> group.getTemplateThemeId() == id).toList();
        if (!affectedGroups.isEmpty()) {
            BusinessAssert.isFalse(templateRepository.hasUncoveredActiveScenes(id, replacementThemeId),
                BotManagementErrorCode.TEMPLATE_THEME_REPLACEMENT_INCOMPLETE);
            affectedGroups.forEach(group -> group.setTemplateThemeId(replacementThemeId));
            groupRepository.flush();
            topologyInvalidator.invalidateAfterCommit();
        } else {
            topologyInvalidator.invalidateTemplatesAfterCommit();
        }
        templateRepository.deleteForTheme(id);
        themeRepository.delete(sourceTheme);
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
            List<BotTemplateDTO>> templates = templateRepository.findAllByOrderByThemeIdAscTemplateCodeAsc().stream()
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
        long id = templateRepository.save(template).getId();
        topologyInvalidator.invalidateTemplatesAfterCommit();
        return id;
    }

    /**
     * 更新机器人模板管理。
     *
     * @param id 目标机器人模板管理的标识
     * @param request 业务输入中的机器人模板保存
     */
    @Override
    @Transactional
    public void update(long id, BotTemplateSaveDTO request) {
        requireTheme(request.themeId());
        BotCommandTemplate template = template(id);
        BusinessAssert.isTrue(template.getThemeId() == request.themeId(),
            BotManagementErrorCode.TEMPLATE_THEME_MISMATCH);
        applyTemplate(template, request);
        topologyInvalidator.invalidateTemplatesAfterCommit();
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
        long themeId = templateRepository.findThemeIdById(id)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.TEMPLATE_NOT_FOUND));
        requireTheme(themeId);
        BotCommandTemplate template = template(id);
        if (replacementTemplateId == null) {
            BusinessAssert.isFalse(template.isEnabled() && (themeId == CommandTemplateConstants.DEFAULT_THEME_ID
                || groupRepository.existsByTemplateThemeId(themeId)), BotManagementErrorCode.TEMPLATE_REPLACEMENT_REQUIRED);
        } else {
            replaceScene(template, replacementTemplateId);
        }
        templateRepository.delete(template);
        topologyInvalidator.invalidateTemplatesAfterCommit();
    }

    /** 在同一事务内让替换模板接管唯一启用场景。 */
    private void replaceScene(BotCommandTemplate template, long replacementTemplateId) {
        BotCommandTemplate replacement = template(replacementTemplateId);
        BusinessAssert.isTrue(template.isEnabled() && !replacement.isEnabled()
            && replacement.getThemeId() == template.getThemeId()
            && Objects.equals(replacement.getCommandId(), template.getCommandId())
            && Objects.equals(replacement.getScene(), template.getScene()), BotManagementErrorCode.TEMPLATE_REPLACEMENT_INVALID);
        // 同一场景只允许一个启用模板，先释放唯一约束，再切换，最后清理原记录。
        template.setEnabled(false);
        templateRepository.flush();
        replacement.setEnabled(true);
        templateRepository.flush();
    }

    /**
     * 返回模板。
     *
     * @param id 目标机器人模板管理的标识
     * @return 机器人命令模板
     */
    private BotCommandTemplate template(long id) {
        return templateRepository.findById(id)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.TEMPLATE_NOT_FOUND));
    }

    /**
     * 校验必需的主题。
     *
     * @param id 目标机器人模板管理的标识
     * @return 机器人模板主题
     */
    private BotTemplateTheme requireTheme(long id) {
        return themeRepository.lockById(id)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.TEMPLATE_THEME_NOT_FOUND));
    }

    /**
     * 应用主题。
     *
     * @param theme 主题
     * @param request 业务输入中的机器人模板主题保存
     */
    private void applyTheme(BotTemplateTheme theme, BotTemplateThemeSaveDTO request) {
        theme.setName(request.name().trim());
        theme.setDescription(request.description() == null ? "" : request.description().trim());
    }

    /**
     * 应用模板。
     *
     * @param template 模板
     * @param request 业务输入中的机器人模板保存
     */
    private void applyTemplate(BotCommandTemplate template, BotTemplateSaveDTO request) {
        String scene = CharSequenceUtil.isBlank(request.scene()) ? null : request.scene().trim();
        validateScene(request.commandId(), scene);
        BusinessAssert.isTrue(!CharSequenceUtil.isBlank(request.htmlContent()),
            BotManagementErrorCode.HTML_TEMPLATE_REQUIRED);
        String code = request.templateCode().trim().toLowerCase(Locale.ROOT);
        long exceptId = Objects.requireNonNullElse(template.getId(), 0L);
        BusinessAssert.isTrue(!templateRepository.existsWithCode(template.getThemeId(), code, exceptId),
            BotManagementErrorCode.TEMPLATE_CODE_CONFLICT);
        boolean enabled = request.enabled() && scene != null;
        if (enabled) {
            BusinessAssert.isTrue(
                !templateRepository.existsWithActiveScene(template.getThemeId(), request.commandId(), scene, exceptId),
                BotManagementErrorCode.TEMPLATE_SCENE_CONFLICT);
        }
        template.setTemplateCode(code);
        template.setName(request.name().trim());
        template.setCommandId(request.commandId());
        template.setScene(scene);
        template.setHtmlContent(request.htmlContent());
        template.setEnabled(enabled);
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
        BotCommand botCommand = commandRepository.findById(commandId)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.TEMPLATE_COMMAND_NOT_FOUND));
        boolean declared = scene != null && commandRegistry.templateScenes(botCommand.getCode()).stream()
            .anyMatch(candidate -> candidate.code().equals(scene));
        BusinessAssert.isTrue(declared, BotManagementErrorCode.TEMPLATE_SCENE_INVALID);
    }
}
