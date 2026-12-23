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

package cn.zclabs.panova.infrastructure.i18n;

import cn.zclabs.panova.modules.system.application.dto.user.SysUserCreateDTO;
import jakarta.validation.ConstraintViolation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.MessageSourceAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.io.IOException;
import java.net.URL;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证多模块 i18n 资源自动加载，且不破坏原有 messages 与 ValidationMessages 的解析
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
class MultiModuleMessageSourceTest {

    @AfterEach
    void resetLocale() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void extractsBasenameByStrippingLocaleSuffixAndExtension() {
        assertThat(MessageSourceConfiguration.extractBasename("workflow-messages.properties"))
            .isEqualTo("workflow-messages");
        assertThat(MessageSourceConfiguration.extractBasename("workflow-messages_en_US.properties"))
            .isEqualTo("workflow-messages");
        assertThat(MessageSourceConfiguration.extractBasename("workflow-messages_zh_CN.properties"))
            .isEqualTo("workflow-messages");
        assertThat(MessageSourceConfiguration.extractBasename("file-storage-s3-messages_zh_Hans_CN.properties"))
            .isEqualTo("file-storage-s3-messages");
        assertThat(MessageSourceConfiguration.extractBasename("sample-api-validation-messages_en_US.properties"))
            .isEqualTo("sample-api-validation-messages");
        assertThat(MessageSourceConfiguration.extractBasename("messages.properties")).isNull();
        assertThat(MessageSourceConfiguration.extractBasename("workflow-messages-extra.properties")).isNull();
    }

    @Test
    void loadsCoreAndDiscoveredModuleBundlesWithConfiguredEncodingAndFallback() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(MessageSourceAutoConfiguration.class))
            .withUserConfiguration(MessageSourceConfiguration.class)
            .withPropertyValues(
                "spring.messages.basename=i18n/messages,ValidationMessages",
                "spring.messages.encoding=UTF-8",
                "spring.messages.fallback-to-system-locale=false");

        runner.run(context -> {
            assertThat(context).hasSingleBean(ResourceBundleMessageSource.class);
            ResourceBundleMessageSource messageSource = context.getBean(ResourceBundleMessageSource.class);
            assertThat(messageSource.getBasenameSet()).contains(
                "i18n/messages",
                "ValidationMessages",
                "i18n/panova-boot-infrastructure-messages",
                "i18n/system-core-messages",
                "i18n/system-core-validation-messages",
                "i18n/sample-module-messages",
                "i18n/locale-only-messages");

            new I18nUtils(messageSource);

            // 1. 基础业务消息和参数格式化保持兼容
            LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);
            assertThat(I18nUtils.getMessage("system.org.code.already-exists", "ORG-01"))
                .isEqualTo("组织编码 ORG-01 已存在");
            LocaleContextHolder.setLocale(Locale.US);
            assertThat(I18nUtils.getMessage("system.org.code.already-exists", "ORG-01"))
                .isEqualTo("Organization code ORG-01 already exists");

            // 2. 自动加载的模块消息支持中英文切换与参数替换
            LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);
            assertThat(I18nUtils.getMessageOrDefault("test.module.greeting", ""))
                .isEqualTo("来自扩展模块的消息：{0}");
            assertThat(messageSource.getMessage("test.module.greeting", new Object[]{"Panova"}, Locale.SIMPLIFIED_CHINESE))
                .isEqualTo("来自扩展模块的消息：Panova");
            assertThat(messageSource.getMessage("test.module.greeting", new Object[]{"Panova"}, Locale.US))
                .isEqualTo("Message from extension module: Panova");

            // 3. 仅带语言后缀的模块资源也能匹配基名并读取
            assertThat(messageSource.getMessage("test.locale.only", null, Locale.SIMPLIFIED_CHINESE))
                .isEqualTo("仅带语言后缀的模块消息");
            assertThat(messageSource.getMessage("test.locale.only", null, Locale.US))
                .isEqualTo("Module message with locale suffix only");

            // 4. Bean Validation 校验消息正常生效
            try (LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean()) {
                validator.setValidationMessageSource(messageSource);
                validator.afterPropertiesSet();
                LocaleContextHolder.setLocale(Locale.US);
                Set<String> messages = validator.validate(new SysUserCreateDTO()).stream()
                    .map(ConstraintViolation::getMessage)
                    .collect(Collectors.toSet());
                assertThat(messages).containsExactlyInAnyOrder(
                    "Please enter an account", "Please enter a password");
            }
        });
    }

    @Test
    void coreResourceNamesAppearOnceFromCommonWithoutShadowing() throws IOException {
        ClassLoader loader = getClass().getClassLoader();
        for (String resource : List.of(
            "i18n/messages.properties",
            "i18n/messages_en_US.properties",
            "ValidationMessages.properties",
            "ValidationMessages_en_US.properties")) {
            List<URL> matches = Collections.list(loader.getResources(resource));
            assertThat(matches).as(resource).hasSize(1);
            assertThat(matches.getFirst().toString()).as(resource).contains("panova-boot-common");
        }
    }
}
