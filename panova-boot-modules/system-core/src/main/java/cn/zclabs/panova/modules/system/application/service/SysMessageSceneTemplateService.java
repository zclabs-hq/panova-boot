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

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageScene;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageTemplate;
import cn.zclabs.panova.modules.system.domain.model.MessageSceneConfig;
import cn.zclabs.panova.modules.system.domain.model.MessageTemplateIssue;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageSceneRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageTemplateRepository;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageSceneChannel;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageDisplayNames;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageSceneRegistry;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageTemplateGuard;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysNoticeMessageSceneProvider;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 负责消息场景与模板的关联校验、变更影响复查以及全量模板可用性检查
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-12
 */
@Service
@RequiredArgsConstructor
public class SysMessageSceneTemplateService {

    private final MessageSceneRegistry messageSceneRegistry;

    private final SysMessageSceneRepository sysMessageSceneRepository;
    private final SysMessageTemplateRepository sysMessageTemplateRepository;

    private final MessageTemplateGuard messageTemplateGuard;

    /**
     * 修改模板前校验直接关联、继承关联和预置引用它的各工作区场景
     * 未保存配置的租户按平台配置校验，已移除场景跳过
     *
     * @param template 修改后的模板
     * @throws BizException 有场景配置不满足时，指出场景、模板和租户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public void checkTemplateUsages(SysMessageTemplate template) {
        if (template.getTenantId() == null) {
            checkPresetUsages(template);
        }
        for (SysMessageScene scene : sysMessageSceneRepository.findByTemplateCode(template.getTenantId(),
            template.getCode())) {
            MessageSceneDefinition definition = messageSceneRegistry.findScene(scene.getSceneCode()).orElse(null);
            if (definition == null) {
                continue;
            }

            // 1. 租户自己的关联，渠道受平台当前的开放范围约束
            if (scene.getTenantId() != null) {
                SysMessageScene platform = sysMessageSceneRepository.findBySceneCode(null, scene.getSceneCode());
                MessageSceneConfig config = MessageSceneConfig.builder()
                    .definition(definition)
                    .tenantId(scene.getTenantId())
                    .saved(scene)
                    .platform(platform)
                    .build();
                checkTemplate(config, template, config.effectiveChannels());
                continue;
            }

            // 2. 平台的关联，以及保存了场景配置但沿用平台关联的租户
            MessageSceneConfig config = MessageSceneConfig.builder()
                .definition(definition)
                .saved(scene)
                .platform(scene)
                .build();
            checkTemplate(config, template, config.effectiveChannels());
            for (SysMessageScene tenantScene : sysMessageSceneRepository.findTenantScenesBySceneCode(scene.getSceneCode())) {
                MessageSceneConfig tenantConfig = MessageSceneConfig.builder()
                    .definition(definition)
                    .tenantId(tenantScene.getTenantId())
                    .saved(tenantScene)
                    .platform(scene)
                    .build();
                if (tenantConfig.inheritsTemplates()) {
                    checkTemplate(tenantConfig, template, tenantConfig.effectiveChannels());
                }
            }
        }
    }

    /**
     * 列出平台和保存了场景配置的租户中不满足场景要求的可用模板，启动时据此告警
     * 没有场景配置的租户与平台配置相同，不重复列出
     *
     * @return {@link List} 模板问题，没有时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public List<MessageTemplateIssue> listAllTemplateIssues() {
        // 1. 两次批量查询加载全部场景配置与模板，在内存中按工作区建立索引后再逐项核对
        List<SysMessageScene> allScenes = sysMessageSceneRepository.findAll();
        Map<String, SysMessageScene> platformScenes = new HashMap<>();
        Map<String, List<SysMessageScene>> tenantScenesByCode = new HashMap<>();
        for (SysMessageScene scene : allScenes) {
            if (scene.getTenantId() == null) {
                platformScenes.putIfAbsent(scene.getSceneCode(), scene);
            } else {
                tenantScenesByCode.computeIfAbsent(scene.getSceneCode(), _ -> new ArrayList<>()).add(scene);
            }
        }
        TemplateCatalog templateCatalog = TemplateCatalog.from(sysMessageTemplateRepository.findAll());

        // 2. 平台未单独保存配置时也须校验，租户只校验额外保存了配置的记录
        List<MessageTemplateIssue> issues = new ArrayList<>();
        for (MessageSceneDefinition definition : messageSceneRegistry.listTemplateScenes()) {
            SysMessageScene platform = platformScenes.get(definition.code());
            issues.addAll(listTemplateIssues(MessageSceneConfig.builder()
                .definition(definition)
                .saved(platform)
                .platform(platform)
                .build(), templateCatalog));
            for (SysMessageScene tenantScene : tenantScenesByCode.getOrDefault(definition.code(), List.of())) {
                issues.addAll(listTemplateIssues(MessageSceneConfig.builder()
                    .definition(definition)
                    .tenantId(tenantScene.getTenantId())
                    .saved(tenantScene)
                    .platform(platform)
                    .build(), templateCatalog));
            }
        }
        return issues;
    }

    /**
     * 校验并去重场景模板关联，保持提交顺序，预置模板不另存关联
     * 租户未提交时继承平台关联，平台未提交及默认模板为空时使用预置模板
     * 平台仅可关联平台模板，租户可关联本租户或平台模板
     *
     * @param config              当前工作区的配置
     * @param scene               待保存的配置
     * @param templateCodes       页面提交的关联，可为空
     * @param defaultTemplateCode 页面提交的默认模板，可为空
     * @throws BizException 模板不存在、不属于本工作区或默认模板不在关联中时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    void applyTemplates(MessageSceneConfig config, SysMessageScene scene, List<String> templateCodes,
                        String defaultTemplateCode) {
        // 1. 去重并去掉预置模板和额外的预置模板；平台的空关联与未设置相同
        String preset = config.presetTemplateCode();
        List<String> codes = templateCodes == null || config.definition() == SysNoticeMessageSceneProvider.MANUAL ? null
            : templateCodes.stream().map(StringUtils::trimToNull).filter(Objects::nonNull)
            .filter(code -> !config.definition().isPresetTemplate(code)).distinct().toList();
        if (codes != null && codes.isEmpty() && !config.tenant()) {
            codes = null;
        }
        String defaultCode = StringUtils.trimToNull(defaultTemplateCode);
        if (codes == null || preset.equals(defaultCode)) {
            defaultCode = null;
        }
        if (defaultCode != null && !codes.contains(defaultCode)) {
            throw BizException.i18n("message.scene.template.default-invalid");
        }

        // 2. 只能关联本工作区和平台的模板
        if (codes != null) {
            Set<String> found = sysMessageTemplateRepository.findVisibleByCodes(config.tenantId(), codes).stream()
                .map(SysMessageTemplate::getCode).collect(Collectors.toSet());
            codes.stream().filter(code -> !found.contains(code)).findFirst().ifPresent(code -> {
                throw BizException.i18n("message.scene.template.invalid", code);
            });
        }
        scene.setTemplateCodes(codes);
        scene.setDefaultTemplateCode(defaultCode);
    }

    /**
     * 检查一份场景配置的可用模板：关联的模板逐一检查；默认模板是预置模板时，它也要覆盖有效渠道
     * 预置模板不是默认模板时只在指定时使用，不要求覆盖之后开放的渠道
     *
     * @param config 场景配置
     * @throws BizException 有模板不满足场景时，指出场景和模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    void checkTemplates(MessageSceneConfig config) {
        List<MessageSceneChannel> channels = config.effectiveChannels();
        forEachTemplate(config, (code, template) -> {
            if (template == null) {
                throw BizException.i18n("message.scene.template.invalid", code);
            }
            checkTemplate(config, template, channels);
        });
    }

    /**
     * 平台配置变化时，检查保存了场景配置的租户：渠道按新的平台上限过滤，沿用平台关联的租户按新的关联检查
     * 没有场景配置的租户与平台配置相同，调用方已检查过
     *
     * @param definition 场景定义
     * @param platform   变化后的平台配置；恢复默认时为空
     * @throws BizException 有租户的模板不满足场景时，指出租户、场景和模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    void checkTenantTemplates(MessageSceneDefinition definition, SysMessageScene platform) {
        for (SysMessageScene tenantScene : sysMessageSceneRepository.findTenantScenesBySceneCode(definition.code())) {
            checkTemplates(MessageSceneConfig.builder()
                .definition(definition)
                .tenantId(tenantScene.getTenantId())
                .saved(tenantScene)
                .platform(platform)
                .build());
        }
    }

    /**
     * 检查一份模板满足场景：变量和区段都由场景声明或系统内置，有效渠道 × 已选语言都有完整内容，短信账号一致
     * 检查的是其他工作区的配置时，信息中一并指出租户
     *
     * @param config   场景配置
     * @param template 模板
     * @param channels 场景的有效渠道
     * @throws BizException 不满足时，指出场景和模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    void checkTemplate(MessageSceneConfig config, SysMessageTemplate template, List<MessageSceneChannel> channels) {
        MessageSceneDefinition definition = config.definition();
        try {
            messageTemplateGuard.checkTemplate(definition, template);
            messageTemplateGuard.checkCoverage(template, channels);
        } catch (BizException ex) {
            String sceneName = I18nUtils.getMessage(definition.nameKey());
            String templateName = MessageDisplayNames.template(template.getName());
            if (Objects.equals(config.tenantId(), UserContextHolder.tenantId())) {
                throw BizException.i18n(ResultCode.BAD_REQUEST, "message.template.scene-conflict", ex, sceneName,
                    templateName, I18nUtils.getMessage(ex));
            }
            throw BizException.i18n(ResultCode.BAD_REQUEST, "message.template.tenant-conflict", ex,
                config.tenantId(), sceneName, templateName, I18nUtils.getMessage(ex));
        }
    }

    /**
     * 按保存时的规则检查一份场景配置的可用模板，收集全部问题而不中断；
     * 场景定义改了变量或平台调整了渠道后，已保存的关联可能不再满足
     *
     * @param config 场景配置
     * @return {@link List} 模板问题，没有时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    List<MessageTemplateIssue> listTemplateIssues(MessageSceneConfig config) {
        return listTemplateIssues(config, null);
    }

    /**
     * 按保存时的规则检查一份场景配置的可用模板，收集全部问题而不中断；
     * 场景定义改了变量或平台调整了渠道后，已保存的关联可能不再满足
     *
     * @param config          场景配置
     * @param templateCatalog 预加载的全量模板索引，为空时按单个场景从仓储查询
     * @return {@link List} 模板问题，没有时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private List<MessageTemplateIssue> listTemplateIssues(MessageSceneConfig config, TemplateCatalog templateCatalog) {
        // 1. 定义单份模板的变量、区段与有效渠道覆盖检查回调
        List<MessageSceneChannel> channels = config.effectiveChannels();
        List<MessageTemplateIssue> issues = new ArrayList<>();
        BiConsumer<String, SysMessageTemplate> checker = (code, template) -> {
            String reason;
            if (template == null) {
                reason = I18nUtils.getMessage("message.scene.template.invalid", code);
            } else {
                try {
                    messageTemplateGuard.checkTemplate(config.definition(), template);
                    messageTemplateGuard.checkCoverage(template, channels);
                    return;
                } catch (BizException ex) {
                    reason = I18nUtils.getMessage(ex);
                }
            }
            issues.add(new MessageTemplateIssue(config.tenantId(), config.definition().code(), code, reason));
        };

        // 2. 优先使用预加载的全量模板索引遍历，未提供索引时按场景从仓储查询
        if (templateCatalog != null) {
            emitTemplates(config, _ -> templateCatalog.findVisibleMap(config.tenantId()),
                templateCatalog::findPlatform, checker);
        } else {
            forEachTemplate(config, checker);
        }
        return issues;
    }

    /**
     * 依次取出一份场景配置要检查的模板：关联的模板，以及作为默认模板的预置模板
     * 预置模板不是默认模板时只在指定时使用，不要求覆盖之后开放的渠道
     *
     * @param config 场景配置
     * @param action 处理一份模板，参数为编码和模板；关联的模板已不存在时模板为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private void forEachTemplate(MessageSceneConfig config, BiConsumer<String, SysMessageTemplate> action) {
        emitTemplates(config,
            codes -> sysMessageTemplateRepository.findVisibleByCodes(config.tenantId(), codes).stream()
                .collect(Collectors.toMap(SysMessageTemplate::getCode, Function.identity())),
            presetCode -> sysMessageTemplateRepository.findByCode(null, presetCode),
            action);
    }

    /**
     * 统一按场景配置遍历关联模板和作为默认模板的预置模板
     *
     * @param config         场景配置
     * @param visibleLoader  按关联编码集合加载当前工作区可见模板映射的查询函数
     * @param platformLoader 按编码加载平台预置模板的查询函数
     * @param action         处理一份模板的回调，关联模板不存在时模板参数为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private void emitTemplates(MessageSceneConfig config,
                               Function<List<String>, Map<String, SysMessageTemplate>> visibleLoader,
                               Function<String, SysMessageTemplate> platformLoader,
                               BiConsumer<String, SysMessageTemplate> action) {
        // 1. 读取关联模板并逐条回调
        List<String> codes = config.templateCodes();
        if (!codes.isEmpty()) {
            Map<String, SysMessageTemplate> templates = visibleLoader.apply(codes);
            for (String code : codes) {
                action.accept(code, templates.get(code));
            }
        }

        // 2. 使用预置模板作为默认模板时，它也须覆盖当前有效渠道
        if (config.defaultTemplateCode() == null && config.definition() != SysNoticeMessageSceneProvider.MANUAL) {
            SysMessageTemplate preset = platformLoader.apply(config.presetTemplateCode());
            if (preset != null) {
                action.accept(preset.getCode(), preset);
            }
        }
    }

    /**
     * 平台模板是一些场景的预置模板时，按这些场景检查：变量始终要满足，场景以它为默认模板时还要覆盖场景的有效渠道；
     * 平台和保存了场景配置的租户分别检查，没有场景配置的租户与平台相同
     *
     * @param template 修改后的平台模板
     * @throws BizException 有场景配置不满足时，指出场景、模板和租户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private void checkPresetUsages(SysMessageTemplate template) {
        for (MessageSceneDefinition definition : messageSceneRegistry.listPresetScenes(template.getCode())) {
            // 1. 先校验平台配置，没有单独场景配置的租户沿用相同结果
            SysMessageScene platform = sysMessageSceneRepository.findBySceneCode(null, definition.code());
            MessageSceneConfig platformConfig = MessageSceneConfig.builder()
                .definition(definition)
                .saved(platform)
                .platform(platform)
                .build();
            checkPreset(platformConfig, template);

            // 2. 再按已保存配置的租户分别检查预置模板
            for (SysMessageScene tenantScene : sysMessageSceneRepository.findTenantScenesBySceneCode(definition.code())) {
                MessageSceneConfig tenantConfig = MessageSceneConfig.builder()
                    .definition(definition)
                    .tenantId(tenantScene.getTenantId())
                    .saved(tenantScene)
                    .platform(platform)
                    .build();
                checkPreset(tenantConfig, template);
            }
        }
    }

    /**
     * 按一份场景配置检查它的预置模板；预置模板不是默认模板时只检查变量
     *
     * @param config   场景配置
     * @param template 预置模板
     * @throws BizException 不满足时，指出场景和模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private void checkPreset(MessageSceneConfig config, SysMessageTemplate template) {
        checkTemplate(config, template, config.defaultTemplateCode() == null ? config.effectiveChannels() : List.of());
    }

    /**
     * 预加载全量消息模板后的内存索引，租户模板优先于同编码平台模板
     *
     * @param platformByCode 平台模板（编码为键）
     * @param tenantByCode   租户可见模板（租户 ID → 编码 → 模板，已预先合并平台模板）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private record TemplateCatalog(Map<String, SysMessageTemplate> platformByCode,
                                   Map<Long, Map<String, SysMessageTemplate>> tenantByCode) {

        /**
         * 从全量模板列表构建内存索引
         *
         * @param templates 全量未删除模板
         * @return {@link TemplateCatalog} 模板索引
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-12
         */
        static TemplateCatalog from(List<SysMessageTemplate> templates) {
            Map<String, SysMessageTemplate> platform = new HashMap<>();
            Map<Long, List<SysMessageTemplate>> byTenant = new HashMap<>();
            for (SysMessageTemplate template : templates) {
                if (template.getTenantId() == null) {
                    platform.putIfAbsent(template.getCode(), template);
                } else {
                    byTenant.computeIfAbsent(template.getTenantId(), _ -> new ArrayList<>()).add(template);
                }
            }
            Map<Long, Map<String, SysMessageTemplate>> visibleByTenant = new HashMap<>();
            byTenant.forEach((tenantId, tenantTemplates) -> {
                Map<String, SysMessageTemplate> merged = new HashMap<>(platform);
                tenantTemplates.forEach(template -> merged.put(template.getCode(), template));
                visibleByTenant.put(tenantId, merged);
            });
            return new TemplateCatalog(platform, visibleByTenant);
        }

        /**
         * 返回工作区可见模板映射；平台返回平台模板，租户优先返回本租户同编码模板
         *
         * @param tenantId 租户 ID，平台为 {@code null}
         * @return {@link Map} 编码到模板的映射
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-12
         */
        Map<String, SysMessageTemplate> findVisibleMap(Long tenantId) {
            if (tenantId == null) {
                return platformByCode;
            }
            return tenantByCode.getOrDefault(tenantId, platformByCode);
        }

        /**
         * 按编码查询平台模板
         *
         * @param code 模板编码
         * @return {@link SysMessageTemplate} 平台模板；不存在时为 {@code null}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-12
         */
        SysMessageTemplate findPlatform(String code) {
            return platformByCode.get(code);
        }
    }
}
