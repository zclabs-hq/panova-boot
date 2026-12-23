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

package cn.zclabs.panova.modules.system.infrastructure.startup;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageTemplate;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageTemplateRepository;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageSceneRegistry;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageTemplateGuard;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 启动时校验场景的预置模板（含额外的预置模板）及变量，缺失或不匹配时中止启动并报告编码
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-12
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MessagePresetTemplateChecker implements ApplicationRunner {

    private final MessageSceneRegistry messageSceneRegistry;

    private final SysMessageTemplateRepository sysMessageTemplateRepository;

    private final MessageTemplateGuard messageTemplateGuard;

    /**
     * 核对全部场景的预置模板
     *
     * @param args 启动参数
     * @throws IllegalStateException 缺少预置模板，或预置模板用到场景没有声明的变量时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    @Override
    public void run(@NonNull ApplicationArguments args) {
        // 1. 一次读取全部预置模板
        List<MessageSceneDefinition> definitions = messageSceneRegistry.listTemplateScenes();
        Map<String, SysMessageTemplate> templates = sysMessageTemplateRepository.findVisibleByCodes(null,
                definitions.stream().flatMap(definition -> definition.presetTemplates().stream())
                    .collect(Collectors.toSet()))
            .stream().collect(Collectors.toMap(SysMessageTemplate::getCode, Function.identity()));

        // 2. 缺少的一并列出，便于一次补齐迁移脚本
        List<String> missing = definitions.stream()
            .flatMap(definition -> definition.presetTemplates().stream()
                .filter(code -> !templates.containsKey(code))
                .map(code -> "%s(%s)".formatted(definition.code(), code)))
            .toList();
        if (!missing.isEmpty()) {
            throw new IllegalStateException("消息场景缺少预置模板，须在迁移脚本中写入平台模板: %s"
                .formatted(String.join(Chars.COMMA_SPACE, missing)));
        }

        // 3. 场景改了变量而模板没有跟着改时，在启动时发现，不等到发送失败
        for (MessageSceneDefinition definition : definitions) {
            for (String code : definition.presetTemplates()) {
                try {
                    messageTemplateGuard.checkTemplate(definition, templates.get(code));
                } catch (BizException ex) {
                    throw new IllegalStateException("预置模板 %s 不符合场景 %s 的变量: %s"
                        .formatted(code, definition.code(), I18nUtils.getMessage(ex)), ex);
                }
            }
        }
        log.info("[消息模板] 预置模板核对完成: scenes={}, templates={}", definitions.size(), templates.size());
    }
}
