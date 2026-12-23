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

package cn.zclabs.panova.modules.sales.domain.constants;

import cn.zclabs.panova.modules.system.api.enums.FileRemovePolicy;
import cn.zclabs.panova.modules.system.api.file.spi.FileCategory;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 销售附件类型的编码、删除策略和附件分类词条
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-06
 */
class SalesFileTypesTest {

    @Test
    void orderTypeKeepsAttachmentsAfterOrderRemoved() {
        assertThat(SalesFileTypes.ORDER.code()).isEqualTo("sales:order");
        assertThat(SalesFileTypes.ORDER.removePolicy()).isEqualTo(FileRemovePolicy.KEEP);
    }

    @Test
    void everySalesOrderCategoryHasChineseAndEnglishNames() {
        var messages = new ResourceBundleMessageSource();
        messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messages.setFallbackToSystemLocale(false);
        messages.setUseCodeAsDefaultMessage(true);

        for (FileCategory category : SalesFileTypes.ORDER.categories()) {
            String key = SalesFileTypes.ORDER.categoryNameKey(category);
            assertThat(messages.getMessage(key, null, Locale.SIMPLIFIED_CHINESE)).isNotEqualTo(key);
            assertThat(messages.getMessage(key, null, Locale.US)).isNotEqualTo(key)
                .isNotEqualTo(messages.getMessage(key, null, Locale.SIMPLIFIED_CHINESE));
        }
    }
}
