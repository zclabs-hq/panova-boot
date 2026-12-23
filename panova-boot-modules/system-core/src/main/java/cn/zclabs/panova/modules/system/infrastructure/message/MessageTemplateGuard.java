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

package cn.zclabs.panova.modules.system.infrastructure.message;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.LocaleUtils;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.modules.system.api.enums.MessageVariableType;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageTemplate;
import cn.zclabs.panova.modules.system.domain.policy.MessageContentPolicy;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageSceneChannel;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageTemplateContent;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageTemplateText;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * 校验模板语法、变量作用域，以及生效渠道各语言内容和短信账号
 * 错误包含渠道、语言和字段位置
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Component
@RequiredArgsConstructor
public class MessageTemplateGuard {

    /**
     * 模板可选的语言，与界面语言一致
     */
    public static final List<String> SUPPORTED_LOCALES = LocaleUtils.SUPPORTED_TAGS;

    /**
     * 短信服务商参数名
     */
    private static final Pattern PROVIDER_PARAM = Pattern.compile("^[A-Za-z0-9_]{1,64}$");

    /**
     * 短信服务商模板编号和签名的最大长度
     */
    private static final int PROVIDER_FIELD_MAX = 200;

    private final MessageSource messageSource;

    /**
     * 结构校验，站内信和邮件的 HTML 正文须已清洗
     *
     * @param definition 场景定义
     * @param template   模板
     * @throws BizException 不符合规则时，信息中带渠道、语言和字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public void checkTemplate(MessageSceneDefinition definition, SysMessageTemplate template) {
        // 1. 检查语言清单及默认语言，拒绝重复或不支持的语言
        List<String> locales = template.getLocales();
        if (ObjectUtils.isEmpty(locales)) {
            throw BizException.i18n("message.template.locale.empty");
        }
        Set<String> seen = new HashSet<>();
        for (String locale : locales) {
            if (!SUPPORTED_LOCALES.contains(locale) || !seen.add(locale)) {
                throw BizException.i18n("message.template.locale.invalid", locale);
            }
        }
        if (!locales.contains(template.getDefaultLocale())) {
            throw BizException.i18n("message.template.locale.default-invalid");
        }

        // 2. 逐渠道检查内容，只允许已选语言，并校验语法、变量和长度
        for (Map.Entry<MessageChannel, Map<String, MessageTemplateContent>> channelEntry
            : template.getContents().entrySet()) {
            MessageChannel channel = Objects.requireNonNull(channelEntry.getKey());
            for (Map.Entry<String, MessageTemplateContent> localeEntry : channelEntry.getValue().entrySet()) {
                String locale = localeEntry.getKey();
                if (!locales.contains(locale)) {
                    throw BizException.i18n("message.template.locale.unselected", MessageDisplayNames.channel(channel),
                        locale);
                }
                MessageTemplateContent content = localeEntry.getValue();
                if (content != null) {
                    checkContent(definition, channel, locale, content);
                }
            }
        }
    }

    /**
     * 完整性校验：每个生效渠道都要有全部已选语言的内容；短信还要绑定同一个账号，并配好服务商模板和签名
     *
     * @param template 模板
     * @param channels 生效渠道
     * @throws BizException 缺少渠道、缺少语言内容或短信配置不匹配时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public void checkCoverage(SysMessageTemplate template, Collection<MessageSceneChannel> channels) {
        for (MessageSceneChannel item : channels) {
            MessageChannel channel = item.channel();
            checkComplete(template, channel);
            if (channel != MessageChannel.SMS) {
                continue;
            }
            if (!Objects.equals(template.getSmsChannelCode(), item.channelCode())) {
                throw BizException.i18n("message.template.sms.account-mismatch",
                    Objects.toString(template.getSmsChannelCode(), Chars.PLACEHOLDER), item.channelCode());
            }
            for (String locale : template.getLocales()) {
                MessageTemplateContent content = template.content(channel, locale);
                if (StringUtils.isAnyBlank(content.providerTemplateCode(), content.signName())) {
                    throw BizException.i18n("message.template.sms.provider-missing", locale);
                }
            }
        }
    }

    /**
     * 检查一个渠道的每种已选语言都有必填内容：站内信和邮件为标题和正文，短信为预览文案
     *
     * @param template 模板
     * @param channel  渠道
     * @throws BizException 渠道或某种语言缺少内容时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public void checkComplete(SysMessageTemplate template, MessageChannel channel) {
        if (!template.getContents().containsKey(channel)) {
            throw BizException.i18n("message.template.channel.missing", MessageDisplayNames.channel(channel));
        }
        for (String locale : template.getLocales()) {
            MessageTemplateContent content = template.content(channel, locale);
            boolean missing = content == null || (channel == MessageChannel.SMS ? StringUtils.isBlank(content.preview())
                : StringUtils.isAnyBlank(content.title(), content.body()));
            if (missing) {
                throw BizException.i18n("message.template.content.missing",
                    MessageDisplayNames.channel(channel), locale);
            }
        }
    }

    /**
     * 执行一项针对某个字段的处理，出错时在信息前加上渠道、语言和字段
     *
     * @param channel 渠道
     * @param locale  语言
     * @param field   字段的 i18n 键后缀，例如 {@code body}
     * @param action  处理
     * @param <T>     结果类型
     * @return {@link T} 处理结果
     * @throws BizException 处理失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public <T> T inField(MessageChannel channel, String locale, String field, Supplier<T> action) {
        try {
            return action.get();
        } catch (BizException ex) {
            String detail = I18nUtils.getMessage(ex);
            throw BizException.i18n(ResultCode.BAD_REQUEST, "message.template.field.error", ex,
                MessageDisplayNames.channel(channel), locale, messageSource.getMessage("message.template.field.%s".formatted(field), null,
                    LocaleContextHolder.getLocale()), detail);
        }
    }

    /**
     * 按渠道校验一种语言的各个字段
     *
     * @param definition 场景定义
     * @param channel    渠道
     * @param locale     语言
     * @param content    内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private void checkContent(MessageSceneDefinition definition, MessageChannel channel, String locale,
                              MessageTemplateContent content) {
        switch (channel) {
            case IN_APP -> {
                checkText(definition, channel, locale, "title", content.title(), MessageContentPolicy.IN_APP_TITLE_MAX,
                    false);
                checkText(definition, channel, locale, "body", content.body(),
                    MessageContentPolicy.IN_APP_BODY_HTML_MAX, true);
                inField(channel, locale, "body", () -> {
                    if (MessageContentPolicy.length(MessageHtmlSanitizer.toPlainText(content.body()))
                        > MessageContentPolicy.IN_APP_BODY_MAX) {
                        throw BizException.i18n("message.template.length.exceeded", MessageContentPolicy.IN_APP_BODY_MAX);
                    }
                    return null;
                });
            }
            case EMAIL -> {
                inField(channel, locale, "subject", () -> {
                    if (MessageContentPolicy.hasLineBreak(content.title())) {
                        throw BizException.i18n("message.template.subject.line-break");
                    }
                    return null;
                });
                checkText(definition, channel, locale, "subject", content.title(),
                    MessageContentPolicy.EMAIL_SUBJECT_MAX, false);
                checkText(definition, channel, locale, "body", content.body(), MessageContentPolicy.EMAIL_BODY_MAX,
                    true);
            }
            case SMS -> {
                checkText(definition, channel, locale, "preview", content.preview(),
                    MessageContentPolicy.SMS_PREVIEW_MAX, false);
                checkSmsProvider(definition, locale, content);
            }
            case WECOM, FEISHU, DINGTALK -> {
                inField(channel, locale, "title", () -> {
                    if (MessageContentPolicy.hasLineBreak(content.title())) {
                        throw BizException.i18n("message.template.subject.line-break");
                    }
                    return null;
                });
                checkText(definition, channel, locale, "title", content.title(), MessageContentPolicy.IM_TITLE_MAX,
                    false);
                checkText(definition, channel, locale, "body", content.body(), MessageContentPolicy.IM_BODY_MAX,
                    false);
            }
        }
    }

    /**
     * 校验一个文本字段：长度、语法、变量和区段是否声明，以及表格变量是否放在允许的位置
     *
     * @param definition 场景定义
     * @param channel    渠道
     * @param locale     语言
     * @param field      字段
     * @param source     模板文本
     * @param maxLength  模板文本的最大长度
     * @param allowTable 是否允许表格变量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private void checkText(MessageSceneDefinition definition, MessageChannel channel, String locale, String field,
                           String source, int maxLength, boolean allowTable) {
        inField(channel, locale, field, () -> {
            if (MessageContentPolicy.length(source) > maxLength) {
                throw BizException.i18n("message.template.length.exceeded", maxLength);
            }
            checkSegments(definition, MessageTemplateText.parse(source).segments(), Map.of(), allowTable);
            return null;
        });
    }

    /**
     * 逐段检查变量和区段：名称须已声明；反向区段只在变量没有值时显示，里面不能再引用同名变量；
     * 表格变量作区段只判断有没有数据行，不受位置限制，输出表格时才检查位置
     *
     * @param definition 场景定义
     * @param segments   片段
     * @param inverted   外层反向区段，按变量名
     * @param allowTable 是否允许输出表格变量
     * @throws BizException 名称未声明、反向区段内引用同名变量或表格变量位置不允许时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private static void checkSegments(MessageSceneDefinition definition, List<MessageTemplateText.Segment> segments,
                                      Map<String, MessageTemplateText.Section> inverted, boolean allowTable) {
        for (MessageTemplateText.Segment segment : segments) {
            switch (segment) {
                case MessageTemplateText.Literal _ -> {
                }
                case MessageTemplateText.Placeholder(String name) -> {
                    MessageSceneDefinition.Variable variable = MessageTemplateRenderer.findVariable(definition, name);
                    checkNotInverted(inverted, name);
                    if (variable.type() == MessageVariableType.TABLE && !allowTable) {
                        throw BizException.i18n("message.template.table.not-allowed", name);
                    }
                }
                case MessageTemplateText.Section section -> {
                    MessageTemplateRenderer.findVariable(definition, section.name());
                    checkNotInverted(inverted, section.name());
                    Map<String, MessageTemplateText.Section> inner = inverted;
                    if (section.inverted()) {
                        inner = new HashMap<>(inverted);
                        inner.put(section.name(), section);
                    }
                    checkSegments(definition, section.children(), inner, allowTable);
                }
            }
        }
    }

    /**
     * 反向区段内不能再引用同名变量，否则输出为空或因缺少取值而发送失败
     *
     * @param inverted 外层反向区段，按变量名
     * @param name     引用的变量名
     * @throws BizException 引用了外层反向区段的变量时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private static void checkNotInverted(Map<String, MessageTemplateText.Section> inverted, String name) {
        MessageTemplateText.Section section = inverted.get(name);
        if (section != null) {
            throw BizException.i18n("message.template.section.inverted-reference", section.openTag(), name);
        }
    }

    /**
     * 校验短信服务商配置的格式：参数名合法，映射到场景声明的非表格变量；
     * 模板编号和签名是否必填由完整性校验按场景是否启用短信决定
     *
     * @param definition 场景定义
     * @param locale     语言
     * @param content    内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    private void checkSmsProvider(MessageSceneDefinition definition, String locale,
                                  MessageTemplateContent content) {
        inField(MessageChannel.SMS, locale, "provider", () -> {
            if (StringUtils.length(content.providerTemplateCode()) > PROVIDER_FIELD_MAX
                || StringUtils.length(content.signName()) > PROVIDER_FIELD_MAX) {
                throw BizException.i18n("message.template.length.exceeded", PROVIDER_FIELD_MAX);
            }
            for (Map.Entry<String, String> entry : content.paramMapping().entrySet()) {
                if (!PROVIDER_PARAM.matcher(entry.getKey()).matches()) {
                    throw BizException.i18n("message.template.sms.param-invalid", entry.getKey());
                }
                MessageSceneDefinition.Variable variable = MessageTemplateRenderer.findVariable(definition,
                    entry.getValue());
                if (variable.type() == MessageVariableType.TABLE) {
                    throw BizException.i18n("message.template.table.not-allowed", entry.getValue());
                }
            }
            return null;
        });
    }
}
