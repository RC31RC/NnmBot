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

    @Override
    public List<BotTemplateThemeDTO> themes() {
        return themeRepository.findAllByOrderByIdAsc().stream().map(theme -> new BotTemplateThemeDTO(theme.getId(),
            theme.getName(), theme.getDescription(), theme.getId() == CommandTemplateConstants.DEFAULT_THEME_ID))
            .toList();
    }

    @Override
    @Transactional
    public long createTheme(BotTemplateThemeSaveDTO request) {
        BotTemplateTheme theme = new BotTemplateTheme();
        applyTheme(theme, request);
        return themeRepository.save(theme).getId();
    }

    @Override
    @Transactional
    public void updateTheme(long id, BotTemplateThemeSaveDTO request) {
        BotTemplateTheme theme = requireTheme(id);
        applyTheme(theme, request);
    }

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

    @Override
    @Transactional
    public long create(BotTemplateSaveDTO request) {
        requireTheme(request.themeId());
        BotCommandTemplate template = new BotCommandTemplate();
        template.setThemeId(request.themeId());
        applyTemplate(template, request);
        return templateRepository.save(template).getId();
    }

    @Override
    @Transactional
    public void update(long id, BotTemplateSaveDTO request) {
        requireTheme(request.themeId());
        BotCommandTemplate template = template(id);
        BusinessAssert.isTrue(template.getThemeId() == request.themeId(),
            BotManagementErrorCode.TEMPLATE_THEME_MISMATCH);
        applyTemplate(template, request);
    }

    @Override
    @Transactional
    public void delete(long id) {
        templateRepository.delete(template(id));
    }

    private BotCommandTemplate template(long id) {
        return templateRepository.findById(id)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.TEMPLATE_NOT_FOUND));
    }

    private BotTemplateTheme requireTheme(long id) {
        return themeRepository.lockById(id)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.TEMPLATE_THEME_NOT_FOUND));
    }

    private void applyTheme(BotTemplateTheme theme, BotTemplateThemeSaveDTO request) {
        theme.setName(request.name().trim());
        theme.setDescription(request.description() == null ? "" : request.description().trim());
    }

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

    private void validateScene(Long commandId, String scene) {
        if (commandId == null && scene == null)
            return;
        BusinessAssert.notNull(commandId, BotManagementErrorCode.TEMPLATE_SCENE_INVALID);
        BotCommand command = commandRepository.findById(commandId)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.TEMPLATE_COMMAND_NOT_FOUND));
        boolean declared = scene != null && commandRegistry.templateScenes(command.getCode()).stream()
            .anyMatch(candidate -> candidate.code().equals(scene));
        BusinessAssert.isTrue(declared, BotManagementErrorCode.TEMPLATE_SCENE_INVALID);
    }
}
