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

import cn.zclabs.panova.common.constants.Chars;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.autoconfigure.context.MessageSourceProperties;
import org.springframework.boot.autoconfigure.context.ResourceBasedMessageSourceConfigurer;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 国际化消息源配置，保留 {@code spring.messages} 原有设置并自动加载各模块类路径下的 {@code i18n/*-messages*.properties}
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-10
 */
@Slf4j
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MessageSourceProperties.class)
public class MessageSourceConfiguration {

    /**
     * 模块消息资源目录
     */
    private static final String I18N_DIR = "i18n";

    /**
     * 扫描所有模块和插件类路径下的扩展消息文件
     */
    private static final String MODULE_MESSAGE_PATTERN = "classpath*:i18n/*-messages*.properties";

    /**
     * 提取去掉语言后缀与扩展名后的资源基名，如 {@code workflow-messages_en_US.properties} 提取为 {@code workflow-messages}
     */
    private static final Pattern BUNDLE_FILENAME_PATTERN =
        Pattern.compile("^([a-zA-Z0-9_-]+-messages)(?:_[a-zA-Z]{2,3}(?:_[a-zA-Z0-9]{2,4})*)?\\.properties$");

    /**
     * 创建消息源，沿用 {@code spring.messages} 的基础基名、编码和回退设置，并追加各模块消息基名
     *
     * @param properties         Spring 消息源配置属性
     * @param applicationContext Spring 应用上下文
     * @return {@link ResourceBundleMessageSource} 国际化消息源
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    @Bean
    public ResourceBundleMessageSource messageSource(MessageSourceProperties properties,
                                                     ApplicationContext applicationContext) {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        new ResourceBasedMessageSourceConfigurer(properties).configure(messageSource);
        Set<String> discovered = discoverModuleBasenames(applicationContext);
        if (!discovered.isEmpty()) {
            messageSource.addBasenames(discovered.toArray(String[]::new));
            log.debug("已自动发现多模块国际化消息基名: {}", discovered);
        }
        return messageSource;
    }

    /**
     * 扫描类路径下的模块消息文件，提取并去重资源基名
     *
     * @param applicationContext 应用上下文
     * @return {@link Set} 资源基名集合，如 {@code i18n/workflow-messages}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    static Set<String> discoverModuleBasenames(org.springframework.core.io.support.ResourcePatternResolver applicationContext) {
        Set<String> basenames = new TreeSet<>();
        try {
            Resource[] resources = applicationContext.getResources(MODULE_MESSAGE_PATTERN);
            for (Resource resource : resources) {
                String basename = extractBasename(resource.getFilename());
                if (basename != null) {
                    basenames.add(I18N_DIR + Chars.SLASH + basename);
                }
            }
        } catch (IOException ex) {
            log.warn("扫描多模块国际化消息资源失败，仅保留基础配置", ex);
        }
        return Set.copyOf(basenames);
    }

    /**
     * 去掉文件名的语言区域后缀与扩展名，提取消息资源基名
     *
     * @param filename 资源文件名
     * @return {@link String} 资源基名；不匹配模块消息命名规则时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    static String extractBasename(String filename) {
        if (StringUtils.isBlank(filename)) {
            return null;
        }
        Matcher matcher = BUNDLE_FILENAME_PATTERN.matcher(filename);
        return matcher.matches() ? matcher.group(1) : null;
    }
}
