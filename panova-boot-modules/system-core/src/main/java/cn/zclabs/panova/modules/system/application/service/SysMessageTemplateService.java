/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev). All rights reserved.
 *
 * This file is part of Panova and is licensed under the Panova Source License, Version 1.0.
 * Free for personal, non-commercial study and internal, non-production evaluation only.
 * Commercial use, production deployment, and customer delivery require prior authorization.
 *
 * Provided "AS IS", without warranty of any kind.
 * See the LICENSE file in the repository root for full terms and authorization requests.
 */

package cn.zclabs.panova.modules.system.application.service;

import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.common.util.LocaleUtils;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.api.enums.MessageCategory;
import cn.zclabs.panova.modules.system.api.enums.MessageVariableType;
import cn.zclabs.panova.modules.system.api.message.dto.MessageTemplateOptionDTO;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.application.assembler.SysMessageTemplateAssembler;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageTemplateCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageTemplatePreviewDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageTemplateUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageTemplateOptionVO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageTemplatePreviewVO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageTemplateVO;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageChannel;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageScene;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageTemplate;
import cn.zclabs.panova.modules.system.domain.model.MessageEmailBrand;
import cn.zclabs.panova.modules.system.domain.model.MessageRenderContext;
import cn.zclabs.panova.modules.system.domain.model.MessageSceneConfig;
import cn.zclabs.panova.modules.system.domain.policy.MessageContentPolicy;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageChannelRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageSceneRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageTemplateRepository;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageSceneChannel;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageTemplateText;
import cn.zclabs.panova.modules.system.infrastructure.message.*;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysNoticeMessageSceneProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.PropertyKey;
import org.springframework.context.MessageSource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 管理工作区消息模板及其场景引用，平台预置模板不可删除
 * 模板变量取引用场景的公共变量和内置变量，保存时校验所有受影响场景及租户配置
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-12
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysMessageTemplateService {

    /**
     * 预览时跳转链接的示例值
     */
    private static final String SAMPLE_ACTION_URL = "https://example.com/message/detail";

    /**
     * 编辑页列出内置变量的顺序
     */
    private static final List<String> BUILT_IN_VARIABLE_ORDER = List.of(MessageTemplateRenderer.RECEIVER_NAME,
        MessageTemplateRenderer.COMPANY_NAME, MessageTemplateRenderer.SYSTEM_NAME, MessageTemplateRenderer.SENT_AT,
        MessageTemplateRenderer.ACTION_URL);

    /**
     * 没有关联场景时校验和预览使用的场景编码，只有内置变量
     */
    private static final String UNLINKED_SCOPE = "template.unlinked";

    /**
     * 从模板创建流程关联场景时检查的场景修改权限
     */
    private static final String SCENE_UPDATE_PERMISSION = "sys:message-scene:update";

    /**
     * 多个场景共用的变量显示名称的键前缀，场景没有单独配置时回退到这里，如审批各事项共用的流程名称、节点名称
     */
    private static final String COMMON_VARIABLE_KEY_PREFIX = "message.variable.common.";

    private final MessageSceneRegistry messageSceneRegistry;

    private final OperationLogRecorder operationLog;

    private final SysMessageChannelRepository sysMessageChannelRepository;
    private final SysMessageSceneRepository sysMessageSceneRepository;
    private final SysMessageTemplateRepository sysMessageTemplateRepository;

    private final SysMessageSceneService sysMessageSceneService;
    private final SysSettingValueService sysSettingValueService;

    private final MessageTemplateGuard messageTemplateGuard;

    private final MessageHtmlSanitizer messageHtmlSanitizer;
    private final MessageSource messageSource;
    private final MessageTemplateRenderer messageTemplateRenderer;

    private final SysMessageTemplateAssembler sysMessageTemplateAssembler;

    /**
     * 列出当前工作区可以查看的模板及使用它的场景，不含各语言内容；租户还能看到平台模板，只读
     *
     * @return {@link List} 模板，本工作区的在前，平台的在后，各自按编码排序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public List<SysMessageTemplateVO> listTemplates() {
        List<MessageSceneConfig> configs = sysMessageSceneService.listConfigs();
        return sysMessageTemplateRepository.findAllVisible(UserContextHolder.tenantId()).stream()
            .map(template -> toVO(template, configs, null))
            .toList();
    }

    /**
     * 场景配置可关联的模板：本工作区的模板在前；租户还可以关联平台模板
     *
     * @return {@link List} 模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public List<SysMessageTemplateOptionVO> listTemplateOptions() {
        Long tenantId = UserContextHolder.tenantId();
        return sysMessageTemplateRepository.findAllVisible(tenantId).stream()
            .map(template -> sysMessageTemplateAssembler.toOptionVO(template,
                tenantId != null && template.getTenantId() == null))
            .toList();
    }

    /**
     * 查询一份模板，含各语言内容和可插入的变量；租户可以查看平台模板，但只读
     *
     * @param id 模板 ID
     * @return {@link SysMessageTemplateVO} 模板
     * @throws BizException 模板不存在或不属于本工作区和平台时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public SysMessageTemplateVO getTemplate(Long id) {
        SysMessageTemplate template = requireVisibleTemplate(id);
        return toVO(template, sysMessageSceneService.listConfigs(), scopeOf(template));
    }

    /**
     * 新建模板时的草稿：复制指定模板的内容，未指定时取场景当前的默认模板，可插入的变量为该场景声明的变量
     *
     * @param sceneCode    场景编码
     * @param templateCode 复制来源的模板编码，须是场景的可用模板；可为空
     * @return {@link SysMessageTemplateVO} 草稿，没有 ID、编码和版本号
     * @throws BizException 场景不存在、不使用模板，或复制来源不在场景的可用模板中时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public SysMessageTemplateVO getTemplateDraft(String sceneCode, String templateCode) {
        MessageSceneDefinition definition = requireTemplateScene(sceneCode);
        MessageSceneConfig config = sysMessageSceneService.getConfig(definition);
        if (templateCode != null && !config.availableTemplate(templateCode)) {
            throw BizException.i18n("message.template.unavailable", I18nUtils.getMessage(definition.nameKey()));
        }
        SysMessageTemplate source = loadTemplate(config, ObjectUtils.getIfNull(templateCode,
            config::effectiveDefaultCode));
        List<MessageSceneChannel> channels = config.effectiveChannels();
        List<MessageChannel> enabled = channelsOf(channels);
        return sysMessageTemplateAssembler.toDraftVO(source,
            List.of(sysMessageTemplateAssembler.toSceneVO(config, enabled, false)), enabled, smsAccount(channels),
            toVariableVOs(definition));
    }

    /**
     * 当前工作区一个场景的可用模板：预置模板在前，其余按关联顺序
     *
     * @param sceneCode 场景编码
     * @return {@link List} 可用模板
     * @throws BizException 场景不存在或不使用模板时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public List<MessageTemplateOptionDTO> listSceneTemplateOptions(String sceneCode) {
        MessageSceneDefinition definition = requireTemplateScene(sceneCode);
        MessageSceneConfig config = sysMessageSceneService.getConfig(definition);
        String defaultCode = config.effectiveDefaultCode();
        Map<String, SysMessageTemplate> linked = sysMessageTemplateRepository
            .findVisibleByCodes(config.tenantId(), config.templateCodes()).stream()
            .collect(Collectors.toMap(SysMessageTemplate::getCode, Function.identity()));
        return Stream.concat(Stream.ofNullable(sysMessageTemplateRepository.findByCode(null, config.presetTemplateCode())),
                config.templateCodes().stream().map(linked::get).filter(Objects::nonNull))
            .map(template -> sysMessageTemplateAssembler.toOptionDTO(template, template.getCode().equals(defaultCode)))
            .toList();
    }

    /**
     * 按准备渠道时的同一份配置选择可用模板
     *
     * @param config       场景配置
     * @param templateCode 指定的模板编码
     * @return {@link SysMessageTemplate} 实际使用的模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    SysMessageTemplate sendTemplateFor(MessageSceneConfig config, String templateCode) {
        MessageSceneDefinition definition = config.definition();
        if (templateCode != null && config.availableTemplate(templateCode)) {
            return loadTemplate(config, templateCode);
        }
        if (templateCode != null) {
            log.warn("[消息模板] 指定的模板不是场景的可用模板，改用默认模板: sceneCode={}, templateCode={}, tenantId={}",
                definition.code(), templateCode, config.tenantId());
        }
        return loadTemplate(config, config.effectiveDefaultCode());
    }

    /**
     * 测试发送使用的模板编码：模板须是当前工作区可以查看的模板，且是场景的可用模板
     *
     * @param definition 场景定义
     * @param templateId 模板 ID
     * @return {@link String} 模板编码
     * @throws BizException 模板不存在，或不是场景的可用模板时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public String getTestTemplateCode(MessageSceneDefinition definition, Long templateId) {
        String code = requireVisibleTemplate(templateId).getCode();
        if (!sysMessageSceneService.getConfig(definition).availableTemplate(code)) {
            throw BizException.i18n("message.template.unavailable", I18nUtils.getMessage(definition.nameKey()));
        }
        return code;
    }

    /**
     * 场景变量的示例值，用于预览和测试发送；没有示例值的文本变量用变量名代替
     *
     * @param definition 场景定义
     * @return {@link Map} 变量名到示例值，不含内置变量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public static Map<String, Object> sampleVariables(MessageSceneDefinition definition) {
        Map<String, Object> values = new LinkedHashMap<>();
        definition.variables().forEach(variable -> {
            if (variable.sample() != null) {
                values.put(variable.name(), variable.sample());
            } else if (variable.type() == MessageVariableType.STRING || variable.type() == MessageVariableType.ENUM) {
                values.put(variable.name(), variable.name());
            }
        });
        return values;
    }

    /**
     * 按场景要求创建模板；操作者有场景修改权限时同时关联，保留场景当前的默认模板
     *
     * @param createDTO 模板及所属场景
     * @return {@link Long} 模板 ID
     * @throws BizException 模板不合法、编码或名称重复、缺少开启渠道的内容或短信账号不匹配时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @BizTransactional
    public Long createTemplate(SysMessageTemplateCreateDTO createDTO) {
        // 1. 组装模板，按所属场景的变量清洗并检查
        MessageSceneDefinition definition = requireTemplateScene(createDTO.sceneCode());
        SysMessageTemplate template = sysMessageTemplateAssembler.toNewEntity(createDTO,
            UserContextHolder.tenantId());
        messageHtmlSanitizer.sanitizeBodies(definition, template);
        messageTemplateGuard.checkTemplate(definition, template);
        validateCode(template);
        validateName(template);
        validateSmsAccount(template.getSmsChannelCode());

        // 2. 保存模板，有场景修改权限时在同一事务内追加关联
        saveNew(template);
        if (StpUtil.hasPermission(SCENE_UPDATE_PERMISSION)) {
            sysMessageSceneService.linkTemplate(definition, template);
        }
        operationLog.create(template.getId(), template.getCode())
            .record("system.operation.message-template.create");
        return template.getId();
    }

    /**
     * 整份更新本工作区模板，编码不变
     * 使用引用场景的公共变量清洗正文，再校验各场景的有效渠道、语言和短信账号
     *
     * @param id        模板 ID
     * @param updateDTO 模板
     * @throws BizException 模板不合法、名称重复、不满足使用它的场景或版本冲突时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @BizTransactional
    public void updateTemplate(Long id, SysMessageTemplateUpdateDTO updateDTO) {
        // 1. 只能修改本工作区的模板，版本一致才保存
        SysMessageTemplate template = requireOwnTemplate(id);
        VersionChecks.assertMatches(template.getVersion(), updateDTO.version());

        // 2. 整份替换内容；预置模板的名称是 i18n 键，页面提交的是翻译后的名称，没有改名时保留键，切换语言后仍按语言显示
        String storedName = template.getName();
        sysMessageTemplateAssembler.updateEntity(updateDTO, template);
        if (template.getName().equals(MessageDisplayNames.template(storedName))) {
            template.setName(storedName);
        }

        // 3. 按使用它的场景共同的变量清洗，并检查名称和短信账号
        MessageSceneDefinition scope = scopeOf(template);
        messageHtmlSanitizer.sanitizeBodies(scope, template);
        validateName(template);
        validateSmsAccount(template.getSmsChannelCode());

        // 4. 校验引用它的场景配置、共同的变量范围，以及预置安全模板必需的变量
        sysMessageSceneService.checkTemplateUsages(template);
        messageTemplateGuard.checkTemplate(scope, template);
        checkPresetVariables(template);

        // 5. 按版本更新，并发修改时按版本冲突处理
        boolean updated;
        try {
            updated = sysMessageTemplateRepository.update(template);
        } catch (DuplicateKeyException ex) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "message.template.name.duplicate", ex, template.getName());
        }
        VersionChecks.assertUpdated(updated);
        operationLog.update(id, template.getCode())
            .record("system.operation.message-template.update");
    }

    /**
     * 删除当前工作区的模板；场景的预置模板不能删除，被任何工作区的场景关联时也不能删除，先在场景中取消关联
     *
     * @param id      模板 ID
     * @param version 读取时的版本号
     * @throws BizException 模板是预置模板、被关联、不属于本工作区或版本冲突时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @BizTransactional
    public void removeTemplate(Long id, Integer version) {
        // 1. 预置模板由场景定义按编码引用，删除后场景将缺少默认可用的模板
        SysMessageTemplate template = requireOwnTemplate(id);
        List<MessageSceneDefinition> presetScenes = presetScenes(template);
        if (!presetScenes.isEmpty()) {
            throw BizException.i18n("message.template.preset-referenced", sceneNames(presetScenes.stream()
                .map(MessageSceneDefinition::code)));
        }

        // 2. 关联它的场景先取消关联
        List<SysMessageScene> linked = sysMessageSceneRepository.findByTemplateCode(template.getTenantId(),
            template.getCode());
        if (!linked.isEmpty()) {
            throw BizException.i18n("message.template.referenced", sceneNames(linked.stream()
                .map(SysMessageScene::getSceneCode)));
        }
        int expectedVersion = VersionChecks.assertMatches(template.getVersion(), version);
        VersionChecks.assertUpdated(sysMessageTemplateRepository.remove(id, expectedVersion));
        operationLog.delete(id, template.getCode())
            .record("system.operation.message-template.remove");
    }

    /**
     * 用变量示例值渲染编辑中的内容，渲染规则与发送一致；邮件套用统一布局，站内信标题按上限截断，
     * 短信给出字数和计费条数；变量范围与编辑时相同
     *
     * @param previewDTO 编辑中的内容，以及模板 ID 或新建模板所属的场景
     * @return {@link SysMessageTemplatePreviewVO} 预览结果
     * @throws BizException 语法、变量或示例值不合法时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public SysMessageTemplatePreviewVO previewTemplate(SysMessageTemplatePreviewDTO previewDTO) {
        // 1. 只接受模板支持的语言，示例文字和日期格式都跟随这个语言
        MessageSceneDefinition definition = previewScope(previewDTO);
        String localeTag = previewDTO.locale();
        if (!MessageTemplateGuard.SUPPORTED_LOCALES.contains(localeTag)) {
            throw BizException.i18n("message.template.locale.invalid", localeTag);
        }
        Locale locale = LocaleUtils.parse(localeTag);
        MessageRenderContext context = new MessageRenderContext(definition, sampleValues(definition, locale), locale,
            currentZone());

        // 2. 按渠道渲染，出错信息带上渠道、语言和字段
        return switch (previewDTO.channel()) {
            case IN_APP -> previewInApp(previewDTO, context);
            case EMAIL -> previewEmail(previewDTO, context);
            case SMS -> previewSms(previewDTO, context);
            case WECOM, FEISHU, DINGTALK -> previewIm(previewDTO, context);
        };
    }

    /**
     * 站内信预览：标题压成一行后按上限截断，正文渲染后再清洗一次，与发送时相同
     *
     * @param previewDTO 编辑中的内容
     * @param context    示例值和语言
     * @return {@link SysMessageTemplatePreviewVO} 预览结果，长度为正文纯文本字数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private SysMessageTemplatePreviewVO previewInApp(SysMessageTemplatePreviewDTO previewDTO,
                                                     MessageRenderContext context) {
        MessageChannel channel = MessageChannel.IN_APP;
        String localeTag = previewDTO.locale();
        String title = messageTemplateGuard.inField(channel, localeTag, "title",
            () -> MessageContentPolicy.singleLine(messageTemplateRenderer.renderText(previewDTO.title(), context)));
        String body = messageTemplateGuard.inField(channel, localeTag, "body",
            () -> messageHtmlSanitizer.sanitize(renderEditingBody(previewDTO.body(), context)));
        boolean truncated = MessageContentPolicy.length(title) > MessageContentPolicy.IN_APP_TITLE_MAX;
        int bodyLength = MessageContentPolicy.length(MessageHtmlSanitizer.toPlainText(body));
        return SysMessageTemplatePreviewVO.builder().channel(channel).locale(localeTag)
            .title(MessageContentPolicy.truncate(title, MessageContentPolicy.IN_APP_TITLE_MAX)).body(body)
            .length(bodyLength).truncated(truncated).build();
    }

    /**
     * 邮件预览：主题压成一行后按上限截断，正文套用统一布局；预览不带 Logo 内嵌图片，
     * 页脚取当前工作区的消息设置
     *
     * @param previewDTO 编辑中的内容
     * @param context    示例值和语言
     * @return {@link SysMessageTemplatePreviewVO} 预览结果，正文为完整的邮件 HTML
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private SysMessageTemplatePreviewVO previewEmail(SysMessageTemplatePreviewDTO previewDTO,
                                                     MessageRenderContext context) {
        MessageChannel channel = MessageChannel.EMAIL;
        String localeTag = previewDTO.locale();
        String subject = messageTemplateGuard.inField(channel, localeTag, "subject",
            () -> MessageContentPolicy.truncate(MessageContentPolicy.singleLine(
                messageTemplateRenderer.renderText(previewDTO.title(), context)), MessageContentPolicy.EMAIL_SUBJECT_MAX));
        String body = messageTemplateGuard.inField(channel, localeTag, "body",
            () -> renderEditingBody(previewDTO.body(), context));
        MessageEmailBrand brand = new MessageEmailBrand(
            Objects.toString(context.values().get(MessageTemplateRenderer.COMPANY_NAME), null), false,
            sysSettingValueService.getMessageSetting(UserContextHolder.tenantId()).emailFooter());
        String html = messageTemplateRenderer.layoutEmail(body, brand,
            Objects.toString(context.values().get(MessageTemplateRenderer.ACTION_URL), null), context.locale());
        return SysMessageTemplatePreviewVO.builder().channel(channel).locale(localeTag).title(subject).body(html)
            .build();
    }

    /**
     * 短信预览：只渲染预览文案，并按渲染后的字数估算计费条数
     *
     * @param previewDTO 编辑中的内容
     * @param context    示例值和语言
     * @return {@link SysMessageTemplatePreviewVO} 预览结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private SysMessageTemplatePreviewVO previewSms(SysMessageTemplatePreviewDTO previewDTO,
                                                   MessageRenderContext context) {
        MessageChannel channel = MessageChannel.SMS;
        String localeTag = previewDTO.locale();
        String preview = messageTemplateGuard.inField(channel, localeTag, "preview",
            () -> messageTemplateRenderer.renderText(previewDTO.preview(), context));
        int length = MessageContentPolicy.length(preview);
        return SysMessageTemplatePreviewVO.builder().channel(channel).locale(localeTag).preview(preview)
            .length(length).segments(MessageContentPolicy.smsSegments(length)).build();
    }

    /**
     * 即时通讯渠道预览：标题压成一行并按上限截断，正文按纯文本/Markdown 渲染，不含邮件页眉页脚
     *
     * @param previewDTO 编辑中的内容
     * @param context    示例值和语言
     * @return {@link SysMessageTemplatePreviewVO} 预览结果，长度为正文字符数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private SysMessageTemplatePreviewVO previewIm(SysMessageTemplatePreviewDTO previewDTO,
                                                  MessageRenderContext context) {
        MessageChannel channel = previewDTO.channel();
        String localeTag = previewDTO.locale();
        String title = messageTemplateGuard.inField(channel, localeTag, "title",
            () -> MessageContentPolicy.singleLine(messageTemplateRenderer.renderText(previewDTO.title(), context)));
        String body = messageTemplateGuard.inField(channel, localeTag, "body",
            () -> messageTemplateRenderer.renderText(previewDTO.body(), context));
        boolean truncated = MessageContentPolicy.length(title) > MessageContentPolicy.IM_TITLE_MAX
            || MessageContentPolicy.length(body) > MessageContentPolicy.IM_BODY_MAX;
        String truncatedTitle = MessageContentPolicy.truncate(title, MessageContentPolicy.IM_TITLE_MAX);
        String truncatedBody = MessageContentPolicy.truncate(body, MessageContentPolicy.IM_BODY_MAX);
        return SysMessageTemplatePreviewVO.builder()
            .channel(channel)
            .locale(localeTag)
            .title(truncatedTitle)
            .body(truncatedBody)
            .length(MessageContentPolicy.length(truncatedBody))
            .truncated(truncated)
            .build();
    }

    /**
     * 渲染编辑中的 HTML 正文；已保存的正文在保存时清洗过，编辑中的还没有，先按保存时的规则清洗再渲染
     *
     * @param body    编辑中的正文
     * @param context 示例值和语言
     * @return {@link String} 渲染后的 HTML
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private String renderEditingBody(String body, MessageRenderContext context) {
        String sanitized = messageHtmlSanitizer.sanitizeTemplate(body, context.definition().tableVariables());
        return messageTemplateRenderer.renderHtml(sanitized, context);
    }

    /**
     * 取支持通用模板的场景；手动发送使用每次填写的正文，不在这里维护
     *
     * @param sceneCode 场景编码
     * @return {@link MessageSceneDefinition} 场景定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private MessageSceneDefinition requireTemplateScene(String sceneCode) {
        MessageSceneDefinition definition = messageSceneRegistry.requireScene(sceneCode);
        if (definition == SysNoticeMessageSceneProvider.MANUAL) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "message.template.not-supported");
        }
        return definition;
    }

    /**
     * 取当前工作区可以查看的模板：本工作区的模板，租户还可以查看平台模板
     *
     * @param id 模板 ID
     * @return {@link SysMessageTemplate} 模板
     * @throws BizException 模板不存在或属于其他租户时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private SysMessageTemplate requireVisibleTemplate(Long id) {
        Long tenantId = UserContextHolder.tenantId();
        SysMessageTemplate template = sysMessageTemplateRepository.findById(id);
        if (template == null || (template.getTenantId() != null && !template.getTenantId().equals(tenantId))) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "message.template.not-found", id);
        }
        return template;
    }

    /**
     * 取当前工作区自己的模板，用于修改和删除
     *
     * @param id 模板 ID
     * @return {@link SysMessageTemplate} 模板
     * @throws BizException 模板不存在、属于其他租户，或租户修改平台模板时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private SysMessageTemplate requireOwnTemplate(Long id) {
        SysMessageTemplate template = requireVisibleTemplate(id);
        if (!Objects.equals(template.getTenantId(), UserContextHolder.tenantId())) {
            throw BizException.i18n(ResultCode.FORBIDDEN, "message.template.readonly");
        }
        return template;
    }

    /**
     * 读取场景的一份可用模板：预置模板和额外的预置模板只取平台的，关联的模板先取本工作区的，再取平台的；
     * 关联的模板已不存在时改用预置模板
     *
     * @param config 场景配置
     * @param code   模板编码，须是场景的可用模板
     * @return {@link SysMessageTemplate} 模板
     * @throws BizException 预置模板也不存在时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private SysMessageTemplate loadTemplate(MessageSceneConfig config, String code) {
        String preset = config.definition().isPresetTemplate(code) ? code : config.presetTemplateCode();

        // 1. 关联模板优先从当前工作区和平台的可见范围读取
        if (!preset.equals(code)) {
            SysMessageTemplate template = sysMessageTemplateRepository.findVisibleByCodes(config.tenantId(),
                List.of(code)).stream().findFirst().orElse(null);
            if (template != null) {
                return template;
            }
            log.warn("[消息模板] 关联的模板已不存在，改用预置模板: sceneCode={}, templateCode={}, tenantId={}",
                config.definition().code(), code, config.tenantId());
        }

        // 2. 预置模板始终从平台读取，关联模板不存在时也使用它
        SysMessageTemplate template = sysMessageTemplateRepository.findByCode(null, preset);
        if (template == null) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "message.template.not-found", preset);
        }
        return template;
    }

    /**
     * 以一份平台模板为预置模板的场景；租户模板不是任何场景的预置模板
     *
     * @param template 模板
     * @return {@link List} 场景定义，按场景编码排序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private List<MessageSceneDefinition> presetScenes(SysMessageTemplate template) {
        return template.getTenantId() != null ? List.of() : messageSceneRegistry.listPresetScenes(template.getCode());
    }

    /**
     * 编辑一份模板时可用的变量范围：各工作区关联它的场景，以及以它为预置模板的场景，共同声明的变量
     *
     * @param template 模板
     * @return {@link MessageSceneDefinition} 只用于校验、清洗和预览的场景定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private MessageSceneDefinition scopeOf(SysMessageTemplate template) {
        Stream<String> linked = sysMessageSceneRepository.findByTemplateCode(template.getTenantId(), template.getCode())
            .stream().map(SysMessageScene::getSceneCode);
        Stream<String> preset = presetScenes(template).stream().map(MessageSceneDefinition::code);
        List<MessageSceneDefinition> definitions = Stream.concat(linked, preset).distinct().sorted()
            .map(messageSceneRegistry::findScene).flatMap(Optional::stream)
            .toList();
        return scopeOf(definitions);
    }

    /**
     * 场景的显示名称，用于提示哪些场景在使用模板；代码中已删除的场景显示编码
     *
     * @param sceneCodes 场景编码
     * @return {@link String} 去重排序后以逗号连接的名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private String sceneNames(Stream<String> sceneCodes) {
        return sceneCodes.distinct().sorted()
            .map(code -> messageSceneRegistry.findScene(code).map(scene -> I18nUtils.getMessage(scene.nameKey()))
                .orElse(code))
            .collect(Collectors.joining(Chars.COMMA_SPACE));
    }

    /**
     * 多个场景共同的变量范围：名称和类型都相同的变量，声明取第一个场景的；只有一个场景时就是该场景，
     * 没有场景时只有内置变量；跳转链接只在每个场景都有跳转动作时提供示例值
     *
     * @param definitions 场景定义
     * @return {@link MessageSceneDefinition} 只用于校验、清洗和预览的场景定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private static MessageSceneDefinition scopeOf(List<MessageSceneDefinition> definitions) {
        // 1. 单个场景直接使用原定义，没有场景时仅提供系统内置变量
        if (definitions.size() == 1) {
            return definitions.getFirst();
        }
        if (definitions.isEmpty()) {
            return MessageSceneDefinition.builder(UNLINKED_SCOPE).category(MessageCategory.SYSTEM).build();
        }

        // 2. 以首个场景创建临时定义，只有全部场景都支持跳转时才提供跳转示例
        MessageSceneDefinition first = definitions.getFirst();
        MessageSceneDefinition.Builder builder = MessageSceneDefinition.builder(first.code()).nameKey(first.nameKey())
            .category(first.category());
        if (definitions.stream().allMatch(definition -> definition.action() != null)) {
            builder.action(first.action().route(), first.action().params().toArray(String[]::new));
        }

        // 3. 只保留各场景名称和类型都一致的变量，避免共用模板引用某个场景没有提供的值
        first.variables().stream()
            .filter(variable -> definitions.stream().allMatch(definition -> definition.variables().stream()
                .anyMatch(other -> other.name().equals(variable.name()) && other.type() == variable.type())))
            .forEach(variable -> {
                if (variable.type() == MessageVariableType.ENUM) {
                    builder.enumVariable(variable.name(), variable.enumKeyPrefix(), variable.sample());
                } else if (variable.maxLength() != null) {
                    builder.variable(variable.name(), variable.type(), variable.maxLength(), variable.sample());
                } else {
                    builder.variable(variable.name(), variable.type(), variable.sample());
                }
            });
        return builder.build();
    }

    /**
     * 预览的变量范围：已有模板取使用它的场景共同的变量，新建模板取所属场景的变量
     *
     * @param previewDTO 预览请求
     * @return {@link MessageSceneDefinition} 场景定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private MessageSceneDefinition previewScope(SysMessageTemplatePreviewDTO previewDTO) {
        if (previewDTO.templateId() != null) {
            return scopeOf(requireVisibleTemplate(previewDTO.templateId()));
        }
        if (StringUtils.isNotBlank(previewDTO.sceneCode())) {
            return requireTemplateScene(previewDTO.sceneCode());
        }
        return scopeOf(List.of());
    }

    /**
     * 模板编码在各工作区内唯一，平台模板与租户模板的编码也不得重名
     * 租户可按编码引用本租户或平台的模板，避免同一编码指向两份可见模板
     *
     * @param template 新建的模板
     * @throws BizException 编码已被使用时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private void validateCode(SysMessageTemplate template) {
        String code = template.getCode();
        if (sysMessageTemplateRepository.existsByCode(template.getTenantId(), code)) {
            throw BizException.i18n("message.template.code.duplicate", code);
        }
        if (template.getTenantId() != null && sysMessageTemplateRepository.existsByCode(null, code)) {
            throw BizException.i18n("message.template.code.platform-duplicate", code);
        }
        if (template.getTenantId() == null && sysMessageTemplateRepository.existsTenantByCode(code)) {
            throw BizException.i18n("message.template.code.tenant-duplicate", code);
        }
    }

    /**
     * 汇总预置模板各渠道、各语言的标题、正文和预览中引用的变量
     * 安全场景声明的每个变量（如验证码）都须在汇总结果中出现
     *
     * @param template 修改后的模板
     * @throws BizException 安全场景声明的变量在预置模板全部内容中均未被引用时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private void checkPresetVariables(SysMessageTemplate template) {
        // 1. 筛出以当前模板为预置模板的安全场景
        List<MessageSceneDefinition> securityScenes = presetScenes(template).stream()
            .filter(definition -> !definition.category().canDisable())
            .toList();
        if (securityScenes.isEmpty()) {
            return;
        }

        // 2. 汇总各渠道和各语言内容中引用的全部变量名
        Set<String> referenced = template.getContents().values().stream()
            .flatMap(byLocale -> byLocale.values().stream())
            .flatMap(content -> Stream.of(content.title(), content.body(), content.preview()))
            .filter(Objects::nonNull)
            .flatMap(source -> MessageTemplateText.parse(source).segments().stream())
            .flatMap(SysMessageTemplateService::segmentVariables)
            .collect(Collectors.toSet());

        // 3. 核对安全场景声明的变量均已被引用
        securityScenes.forEach(definition -> definition.variables().stream()
            .map(MessageSceneDefinition.Variable::name)
            .filter(name -> !referenced.contains(name))
            .findFirst().ifPresent(name -> {
                throw BizException.i18n("message.template.preset.variable-missing",
                    MessageDisplayNames.template(template.getName()),
                    I18nUtils.getMessage(definition.nameKey()), name);
            }));
    }

    /**
     * 收集片段及其嵌套区段中引用的全部变量名
     *
     * @param segment 片段
     * @return {@link Stream} 变量名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private static Stream<String> segmentVariables(MessageTemplateText.Segment segment) {
        return switch (segment) {
            case MessageTemplateText.Placeholder(String name) -> Stream.of(name);
            case MessageTemplateText.Section section -> Stream.concat(Stream.of(section.name()),
                section.children().stream().flatMap(SysMessageTemplateService::segmentVariables));
            default -> Stream.empty();
        };
    }

    /**
     * 模板名称在工作区内唯一
     *
     * @param template 模板
     * @throws BizException 已有同名模板时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private void validateName(SysMessageTemplate template) {
        if (sysMessageTemplateRepository.existsByName(template.getTenantId(), template.getName(), template.getId())) {
            throw BizException.i18n("message.template.name.duplicate", template.getName());
        }
    }

    /**
     * 模板绑定的短信账号必须存在且是短信账号；是否启用由场景保存时检查
     *
     * @param smsChannelCode 短信账号编码，可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private void validateSmsAccount(String smsChannelCode) {
        if (smsChannelCode == null) {
            return;
        }
        SysMessageChannel account = sysMessageChannelRepository.findByCode(smsChannelCode);
        if (account == null || !account.belongsTo(MessageChannel.SMS)) {
            throw BizException.i18n("message.template.sms.account-invalid", smsChannelCode);
        }
    }

    /**
     * 新建模板；并发新建同编码或同名模板时由唯一键拒绝后到的请求
     *
     * @param template 模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private void saveNew(SysMessageTemplate template) {
        try {
            sysMessageTemplateRepository.save(template);
        } catch (DuplicateKeyException ex) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "message.template.duplicate", ex, template.getCode(),
                template.getName());
        }
    }

    /**
     * 预览使用的变量值：场景变量取声明中的示例值；接收人名称优先取当前用户，其余内置变量取示例值
     *
     * @param definition 场景定义
     * @param locale     预览语言
     * @return {@link Map} 变量值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private Map<String, Object> sampleValues(MessageSceneDefinition definition, Locale locale) {
        Map<String, Object> values = sampleVariables(definition);
        UserContext user = UserContextHolder.peek();
        String receiver = user == null ? null
            : MessageDisplayNames.user(user.realName(), user.nickname(), user.account());
        values.put(MessageTemplateRenderer.RECEIVER_NAME,
            Objects.requireNonNullElseGet(receiver, () -> sample("message.template.sample.receiver", locale)));
        values.put(MessageTemplateRenderer.COMPANY_NAME, sample("message.template.sample.company", locale));
        values.put(MessageTemplateRenderer.SYSTEM_NAME, sample("message.template.sample.system", locale));
        values.put(MessageTemplateRenderer.SENT_AT, Instant.now());
        if (definition.action() != null) {
            values.put(MessageTemplateRenderer.ACTION_URL, SAMPLE_ACTION_URL);
        }
        return values;
    }

    /**
     * 按预览语言取示例文字
     *
     * @param key    i18n 键
     * @param locale 预览语言
     * @return {@link String} 示例文字
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private String sample(@PropertyKey(resourceBundle = "i18n.messages") String key, Locale locale) {
        return messageSource.getMessage(key, null, locale);
    }

    /**
     * 当前用户的时区，没有或不支持时使用默认时区
     *
     * @return {@link ZoneId} 时区
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private static ZoneId currentZone() {
        UserContext user = UserContextHolder.peek();
        String zone = user == null ? null : user.timeZone();
        return TimeZones.zoneOrDefault(zone);
    }

    /**
     * 按当前工作区生效场景配置组装模板视图，汇总引用场景、启用渠道和短信账号
     *
     * @param template 模板
     * @param configs  当前工作区全部场景的配置
     * @param scope    编辑时的变量范围；列表传空，不返回内容和变量
     * @return {@link SysMessageTemplateVO} 视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private SysMessageTemplateVO toVO(SysMessageTemplate template, List<MessageSceneConfig> configs,
                                      MessageSceneDefinition scope) {
        String code = template.getCode();
        Set<String> presetScenes = presetScenes(template).stream().map(MessageSceneDefinition::code)
            .collect(Collectors.toSet());

        // 关联模板和预置模板都计入使用场景
        List<MessageSceneConfig> used = configs.stream()
            .filter(config -> config.templateCodes().contains(code) || presetScenes.contains(config.definition().code()))
            .toList();

        // 关联模板须覆盖场景渠道，预置模板仅在作为默认模板时参与渠道汇总
        List<MessageSceneChannel> channels = used.stream()
            .filter(config -> config.templateCodes().contains(code) || config.defaultTemplateCode() == null)
            .flatMap(config -> config.effectiveChannels().stream())
            .toList();

        List<SysMessageTemplateVO.Scene> scenes = used.stream()
            .map(config -> sysMessageTemplateAssembler.toSceneVO(config, channelsOf(config.effectiveChannels()),
                code.equals(config.effectiveDefaultCode())))
            .toList();

        boolean preset = !presetScenes.isEmpty();
        boolean readonly = !Objects.equals(template.getTenantId(), UserContextHolder.tenantId());
        return scope == null
            ? sysMessageTemplateAssembler.toVO(template, preset, readonly, scenes, channelsOf(channels),
            smsAccount(channels))
            : sysMessageTemplateAssembler.toDetailVO(template, preset, readonly, scenes, channelsOf(channels),
            smsAccount(channels), toVariableVOs(scope));
    }

    /**
     * 开启的渠道，按渠道顺序去重
     *
     * @param channels 场景开启的渠道
     * @return {@link List} 渠道
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private static List<MessageChannel> channelsOf(List<MessageSceneChannel> channels) {
        return channels.stream().map(MessageSceneChannel::channel).distinct().sorted().toList();
    }

    /**
     * 场景使用的短信账号，模板的短信配置须属于这个账号
     *
     * @param channels 场景开启的渠道
     * @return {@link String} 账号编码；未开启短信时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private static String smsAccount(List<MessageSceneChannel> channels) {
        return channels.stream().filter(channel -> channel.channel() == MessageChannel.SMS)
            .map(MessageSceneChannel::channelCode).filter(Objects::nonNull).findFirst().orElse(null);
    }

    /**
     * 可插入的变量：场景变量在前，内置变量在后
     *
     * @param definition 场景定义或编辑时的变量范围
     * @return {@link List} 变量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private List<SysMessageTemplateVO.Variable> toVariableVOs(MessageSceneDefinition definition) {
        Stream<SysMessageTemplateVO.Variable> declared = definition.variables().stream()
            .map(variable -> sysMessageTemplateAssembler.toVariableVO(variable,
                variableName(definition, variable.name())));
        Stream<SysMessageTemplateVO.Variable> builtIn = BUILT_IN_VARIABLE_ORDER.stream()
            .map(name -> MessageTemplateRenderer.findVariable(definition, name))
            .map(variable -> sysMessageTemplateAssembler.toBuiltInVariableVO(variable,
                I18nUtils.getMessage("message.variable.builtin.%s".formatted(variable.name()))));
        return Stream.concat(declared, builtIn).toList();
    }

    /**
     * 场景变量的显示名称：先取场景的 {@code 场景名称键.variable.变量名}，再取共用的 {@code message.variable.common.变量名}，
     * 都没有配置时显示变量名
     *
     * @param definition 场景定义
     * @param name       变量名
     * @return {@link String} 当前语言的显示名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private static String variableName(MessageSceneDefinition definition, String name) {
        String common = I18nUtils.getMessageOrDefault(COMMON_VARIABLE_KEY_PREFIX + name, name);
        return I18nUtils.getMessageOrDefault("%s.variable.%s".formatted(definition.nameKey(), name), common);
    }
}
