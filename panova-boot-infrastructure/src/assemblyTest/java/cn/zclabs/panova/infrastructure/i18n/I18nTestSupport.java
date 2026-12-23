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

import org.springframework.context.support.ResourceBundleMessageSource;

/**
 * 为未启动完整 Spring 容器的测试加载实际中英文业务消息资源
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
public final class I18nTestSupport {

    private I18nTestSupport() {
    }

    /**
     * 初始化业务消息源，保持测试与生产使用同一份词条且不依赖主机语言
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    public static void initialize() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        new I18nUtils(source);
    }
}
