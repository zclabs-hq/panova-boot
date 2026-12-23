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

package cn.zclabs.panova.common.util;

import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link LocaleUtils} 语言归一化、解析与排序权重的单元测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
class LocaleUtilsTest {

    @Test
    void checksSupportedTagsIncludingUnderscoreAndCaseVariants() {
        assertThat(LocaleUtils.isSupportedTag("zh-CN")).isTrue();
        assertThat(LocaleUtils.isSupportedTag("en-US")).isTrue();
        assertThat(LocaleUtils.isSupportedTag("zh_cn")).isTrue();
        assertThat(LocaleUtils.isSupportedTag("en_us")).isTrue();

        assertThat(LocaleUtils.isSupportedTag(null)).isFalse();
        assertThat(LocaleUtils.isSupportedTag("   ")).isFalse();
        assertThat(LocaleUtils.isSupportedTag("en")).isFalse();
        assertThat(LocaleUtils.isSupportedTag("fr-FR")).isFalse();
    }

    @Test
    void normalizesTagWithDefaultFallback() {
        assertThat(LocaleUtils.normalizeTag(null)).isEqualTo("zh-CN");
        assertThat(LocaleUtils.normalizeTag("   ")).isEqualTo("zh-CN");
        assertThat(LocaleUtils.normalizeTag("zh_cn")).isEqualTo("zh-CN");
        assertThat(LocaleUtils.normalizeTag("EN_us")).isEqualTo("en-US");
        assertThat(LocaleUtils.normalizeTag("fr_fr")).isEqualTo("fr-FR");
        assertThat(LocaleUtils.normalizeTag("bad@@@")).isEqualTo("bad@@@");
    }

    @Test
    void parsesAndNormalizesLocales() {
        assertThat(LocaleUtils.parse(null)).isEqualTo(Locale.SIMPLIFIED_CHINESE);
        assertThat(LocaleUtils.parse("   ")).isEqualTo(Locale.SIMPLIFIED_CHINESE);
        assertThat(LocaleUtils.parse("bad@@@")).isEqualTo(Locale.SIMPLIFIED_CHINESE);
        assertThat(LocaleUtils.parse("en_us")).isEqualTo(Locale.US);
        assertThat(LocaleUtils.parse("fr-FR").getLanguage()).isEqualTo("fr");

        assertThat(LocaleUtils.normalize(null)).isEqualTo(Locale.SIMPLIFIED_CHINESE);
        assertThat(LocaleUtils.normalize(Locale.ENGLISH)).isEqualTo(Locale.US);
        assertThat(LocaleUtils.normalize(Locale.UK)).isEqualTo(Locale.US);
        assertThat(LocaleUtils.normalize(Locale.JAPAN)).isEqualTo(Locale.SIMPLIFIED_CHINESE);

        assertThat(LocaleUtils.parseNormalized("en")).isEqualTo(Locale.US);
        assertThat(LocaleUtils.parseNormalized("en_us")).isEqualTo(Locale.US);
        assertThat(LocaleUtils.parseNormalized("zh-CN")).isEqualTo(Locale.SIMPLIFIED_CHINESE);
        assertThat(LocaleUtils.parseNormalized("fr-FR")).isEqualTo(Locale.SIMPLIFIED_CHINESE);
    }

    @Test
    void detectsEnglishAndOrdersSupportedLanguagesFirst() {
        assertThat(LocaleUtils.isEnglish(Locale.ENGLISH)).isTrue();
        assertThat(LocaleUtils.isEnglish(Locale.US)).isTrue();
        assertThat(LocaleUtils.isEnglish(Locale.UK)).isTrue();
        assertThat(LocaleUtils.isEnglish(Locale.SIMPLIFIED_CHINESE)).isFalse();
        assertThat(LocaleUtils.isEnglish(null)).isFalse();

        assertThat(LocaleUtils.orderOf("zh-CN")).isZero();
        assertThat(LocaleUtils.orderOf("en-US")).isEqualTo(1);
        assertThat(LocaleUtils.orderOf("en_us")).isEqualTo(1);
        assertThat(LocaleUtils.orderOf("fr-FR")).isEqualTo(2);
        assertThat(LocaleUtils.orderOf(null)).isEqualTo(2);
    }
}
