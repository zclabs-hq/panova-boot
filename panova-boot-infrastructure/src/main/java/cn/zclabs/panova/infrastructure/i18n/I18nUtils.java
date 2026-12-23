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
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.PropertyKey;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContext;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.DefaultMessageSourceResolvable;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * 使用 Spring 注入的消息源和当前线程 Locale 读取国际化文案
 * <p>
 * 静态入口须在组件初始化后调用，本类不自行解析请求头或切换语言
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-10
 */
@Component
public final class I18nUtils {

    /**
     * 写入日志的文案统一使用简体中文，不随当前请求的界面语言变化
     */
    public static final Locale LOG_LOCALE = Locale.SIMPLIFIED_CHINESE;

    /**
     * Spring 容器不可用时使用的默认消息源
     */
    private static final MessageSource FALLBACK_MESSAGE_SOURCE = createFallbackMessageSource();

    /**
     * Spring 初始化的消息源，供静态入口按当前语言读取文案
     */
    private static volatile MessageSource messageSource;

    /**
     * 保存 Spring 管理的消息源，供静态方法统一使用
     *
     * @param messageSource 消息源
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public I18nUtils(MessageSource messageSource) {
        I18nUtils.messageSource = messageSource;
    }

    /**
     * 按消息 key 读取当前 Locale 文案；key 缺失时回退到通用错误提示，资源文件连通用提示也没有时返回 key 本身
     *
     * @param messageKey  消息 key
     * @param messageArgs 格式化参数
     * @return {@link String} 面向用户的提示
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static String getMessage(@PropertyKey(resourceBundle = "i18n.messages") String messageKey, Object... messageArgs) {
        return readMessage(messageKey, LocaleContextHolder.getLocale(), messageArgs);
    }

    /**
     * 按固定日志语言读取文案，异步任务与落库结果不依赖请求线程的语言上下文
     *
     * @param messageKey  消息 key
     * @param messageArgs 格式化参数
     * @return {@link String} 简体中文日志文案
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static String getLogMessage(@PropertyKey(resourceBundle = "i18n.messages") String messageKey, Object... messageArgs) {
        return readMessage(messageKey, LOG_LOCALE, messageArgs);
    }

    /**
     * 使用指定语言读取消息，沿用业务消息的缺失 key 回退规则
     *
     * @param messageKey  消息 key
     * @param locale      目标语言
     * @param messageArgs 格式化参数
     * @return {@link String} 对应语言的文案
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    private static String readMessage(String messageKey, Locale locale, Object[] messageArgs) {
        String[] codes = {messageKey, ResultCode.BAD_REQUEST.getMessageKey()};
        return messageSource().getMessage(
            new DefaultMessageSourceResolvable(codes, messageArgs, messageKey),
            locale);
    }

    /**
     * 按消息 key 读取当前 Locale 文案；key 由代码约定拼出、可能没有配置时使用，缺失时返回调用方给的默认值
     *
     * @param messageKey     消息 key
     * @param defaultMessage key 缺失时的文案
     * @return {@link String} 当前语言的文案或默认值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static String getMessageOrDefault(String messageKey, String defaultMessage) {
        return getMessageOrDefault(messageKey, defaultMessage, LocaleContextHolder.getLocale());
    }

    /**
     * 按消息键读取指定语言的文案，找不到时返回调用方提供的默认值
     *
     * @param messageKey     消息键
     * @param defaultMessage 找不到消息键时使用的默认文案
     * @param locale         目标语言，为空时沿用当前线程语言
     * @return {@link String} 指定语言的文案或默认值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static String getMessageOrDefault(String messageKey, String defaultMessage, Locale locale) {
        return getMessageOrDefault(messageKey, null, defaultMessage, locale);
    }

    /**
     * 按消息键和参数生成指定语言的文案，找不到时返回调用方提供的默认值
     *
     * @param messageKey     消息键
     * @param args           消息占位符参数，允许为空
     * @param defaultMessage 找不到消息键时使用的默认文案
     * @param locale         目标语言，为空时沿用当前线程语言
     * @return {@link String} 指定语言的文案或默认值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static String getMessageOrDefault(String messageKey, Object[] args, String defaultMessage, Locale locale) {
        if (StringUtils.isBlank(messageKey)) {
            return defaultMessage;
        }
        Locale target = Objects.requireNonNullElseGet(locale, LocaleContextHolder::getLocale);
        return messageSource().getMessage(messageKey, args, defaultMessage, target);
    }

    /**
     * 按业务异常上的 messageKey / ResultCode 读取当前 Locale 文案
     *
     * @param exception 业务异常
     * @return {@link String} 面向用户的提示
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static String getMessage(BizException exception) {
        return getMessage(exception, LocaleContextHolder.getLocale());
    }

    /**
     * 按业务异常上的 messageKey / ResultCode 读取指定语言的文案，写日志时传入 {@link #LOG_LOCALE}
     *
     * @param exception 业务异常
     * @param locale    目标语言
     * @return {@link String} 指定语言的提示；自定义 key 缺失时使用结果码的文案，两者都缺失时返回首个 key
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static String getMessage(BizException exception, Locale locale) {
        return getMessage(messageSource(), exception, locale);
    }

    /**
     * 用指定的消息源和语言翻译业务异常，未指定消息源时使用内置的合并消息源
     *
     * @param source    消息源，未指定时使用默认消息源
     * @param exception 业务异常
     * @param locale    目标语言，为空时沿用当前线程语言
     * @return {@link String} 翻译后的错误消息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static String getMessage(MessageSource source, BizException exception, Locale locale) {
        if (exception == null) {
            return null;
        }
        MessageSource effectiveSource = Objects.requireNonNullElse(source, FALLBACK_MESSAGE_SOURCE);
        Locale target = Objects.requireNonNullElseGet(locale, LocaleContextHolder::getLocale);
        String resultCodeKey = exception.getResultCode().getMessageKey();
        String[] codes = StringUtils.isBlank(exception.getMessageKey())
            ? new String[]{resultCodeKey}
            : new String[]{exception.getMessageKey(), resultCodeKey};
        return effectiveSource.getMessage(
            new DefaultMessageSourceResolvable(codes, exception.getMessageArgs(), codes[0]), target);
    }

    /**
     * 获取 Spring 容器不可用时的默认消息源，加载 {@code i18n/messages}、{@code ValidationMessages} 及各模块自动发现的资源包
     *
     * @return {@link MessageSource} 默认消息源
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static MessageSource fallbackMessageSource() {
        return FALLBACK_MESSAGE_SOURCE;
    }

    /**
     * 临时切换当前线程的语言，执行结束后恢复原语言
     *
     * @param locale 目标语言；为空时不改动当前线程语言环境
     * @param action 待执行逻辑
     * @param <T>    返回值类型
     * @return {@code T} 动作执行结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static <T> T callWithLocale(Locale locale, Supplier<T> action) {
        Objects.requireNonNull(action, "action");
        if (locale == null) {
            return action.get();
        }
        LocaleContext previous = LocaleContextHolder.getLocaleContext();
        LocaleContextHolder.setLocale(locale);
        try {
            return action.get();
        } finally {
            if (previous == null) {
                LocaleContextHolder.resetLocaleContext();
            } else {
                LocaleContextHolder.setLocaleContext(previous);
            }
        }
    }

    /**
     * 为独立测试和无 Spring 容器的环境创建 UTF-8 消息源
     *
     * @return {@link ResourceBundleMessageSource} 默认消息源
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static ResourceBundleMessageSource createFallbackMessageSource() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasenames("i18n/messages", "ValidationMessages");
        source.addBasenames(MessageSourceConfiguration.discoverModuleBasenames(
            new org.springframework.core.io.support.PathMatchingResourcePatternResolver()).toArray(String[]::new));
        source.setDefaultEncoding(StandardCharsets.UTF_8.name());
        source.setFallbackToSystemLocale(false);
        return source;
    }

    /**
     * 获取 Spring 已初始化的消息源
     *
     * @return {@link MessageSource} 消息源
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    private static MessageSource messageSource() {
        return Objects.requireNonNull(messageSource, "I18nUtils 尚未初始化");
    }
}
