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

import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContext;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.i18n.SimpleTimeZoneAwareLocaleContext;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Locale;
import java.util.TimeZone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 {@link I18nUtils} 的默认消息源、业务异常翻译和线程语言切换
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
class I18nUtilsTest {

    /**
     * 保存容器注入的静态消息源，供测试结束后恢复
     */
    private MessageSource previousMessageSource;

    /**
     * 标记测试是否替换过静态消息源
     */
    private boolean replacedMessageSource;

    @AfterEach
    void tearDown() {
        LocaleContextHolder.resetLocaleContext();
        if (replacedMessageSource) {
            ReflectionTestUtils.setField(I18nUtils.class, "messageSource", previousMessageSource);
        }
    }

    @Test
    void translatesBizExceptionUsingFallbackMessageSource() {
        MessageSource fallback = I18nUtils.fallbackMessageSource();
        assertThat(I18nUtils.getMessage(fallback, null, Locale.SIMPLIFIED_CHINESE)).isNull();

        BizException specific = BizException.i18n("import.file.count-exceeded", 3);
        String zh = I18nUtils.getMessage(null, specific, Locale.SIMPLIFIED_CHINESE);
        String en = I18nUtils.getMessage(fallback, specific, Locale.US);
        assertThat(zh).contains("3");
        assertThat(en).contains("3").isNotEqualTo(zh);

        BizException codeOnly = BizException.of(ResultCode.FORBIDDEN);
        String forbiddenZh = I18nUtils.getMessage(fallback, codeOnly, Locale.SIMPLIFIED_CHINESE);
        assertThat(forbiddenZh).isNotBlank();
    }

    @Test
    void readsMessageWithArgsOrDefaultValue() {
        previousMessageSource = (MessageSource) ReflectionTestUtils.getField(I18nUtils.class, "messageSource");
        replacedMessageSource = true;
        new I18nUtils(I18nUtils.fallbackMessageSource());

        String zhCount = I18nUtils.getMessageOrDefault(
            "import.file.count-exceeded", new Object[]{5}, "fallback", Locale.SIMPLIFIED_CHINESE);
        String enCount = I18nUtils.getMessageOrDefault(
            "import.file.count-exceeded", new Object[]{5}, "fallback", Locale.US);
        assertThat(zhCount).contains("5");
        assertThat(enCount).contains("5").isNotEqualTo(zhCount);

        assertThat(I18nUtils.getMessageOrDefault(null, new Object[]{1}, "默认值", Locale.US)).isEqualTo("默认值");
        assertThat(I18nUtils.getMessageOrDefault("non.existent.key", new Object[]{1}, "默认值", Locale.US))
            .isEqualTo("默认值");
    }

    @Test
    void restoresLocaleAndTimezoneContextAfterCallWithLocale() {
        LocaleContextHolder.resetLocaleContext();
        String result = I18nUtils.callWithLocale(Locale.US, () -> LocaleContextHolder.getLocale().toLanguageTag());
        assertThat(result).isEqualTo("en-US");
        assertThat(LocaleContextHolder.getLocaleContext()).isNull();

        TimeZone shanghai = TimeZone.getTimeZone("Asia/Shanghai");
        LocaleContextHolder.setLocaleContext(new SimpleTimeZoneAwareLocaleContext(Locale.SIMPLIFIED_CHINESE, shanghai));

        String preserved = I18nUtils.callWithLocale(null, () -> LocaleContextHolder.getLocale().toLanguageTag());
        assertThat(preserved).isEqualTo("zh-CN");

        assertThatThrownBy(() -> I18nUtils.callWithLocale(Locale.US, () -> {
            assertThat(LocaleContextHolder.getLocale()).isEqualTo(Locale.US);
            throw new IllegalStateException("boom");
        })).isInstanceOf(IllegalStateException.class);

        LocaleContext restored = LocaleContextHolder.getLocaleContext();
        assertThat(restored).isInstanceOf(SimpleTimeZoneAwareLocaleContext.class);
        assertThat(restored.getLocale()).isEqualTo(Locale.SIMPLIFIED_CHINESE);
        assertThat(((SimpleTimeZoneAwareLocaleContext) restored).getTimeZone()).isEqualTo(shanghai);
    }
}
