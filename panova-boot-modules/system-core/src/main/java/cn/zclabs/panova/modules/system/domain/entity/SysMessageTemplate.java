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

package cn.zclabs.panova.modules.system.domain.entity;

import cn.zclabs.panova.common.entity.BaseEntity;
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageTemplateContent;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 可供多个场景关联的工作区消息模板，引用的平台模板作为场景预置模板
 * 删除采用带版本校验的物理删除
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
public class SysMessageTemplate extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 3174628851940263517L;

    /**
     * 所属租户 ID，平台模板为空
     */
    private Long tenantId;

    /**
     * 模板编码，创建后不能修改；同一工作区内唯一，场景配置和发送方按编码引用模板
     */
    private String code;

    /**
     * 模板名称，同一工作区内唯一；预置模板为 i18n 键，显示时翻译
     */
    private String name;

    /**
     * 已选语言，例如 {@code zh-CN}、{@code en-US}
     */
    @Builder.Default
    private List<String> locales = List.of();

    /**
     * 默认语言，接收人的语言不在已选语言中时使用
     */
    private String defaultLocale;

    /**
     * 各渠道、各语言的内容
     */
    @Builder.Default
    private Map<MessageChannel, Map<String, MessageTemplateContent>> contents = new EnumMap<>(MessageChannel.class);

    /**
     * 短信模板编号、签名及参数映射所属的渠道账号
     */
    private String smsChannelCode;

    /**
     * 备注
     */
    private String remark;

    /**
     * 取一个渠道、一种语言的内容
     *
     * @param channel 渠道
     * @param locale  语言
     * @return {@link MessageTemplateContent} 内容；没有时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public MessageTemplateContent content(MessageChannel channel, String locale) {
        Map<String, MessageTemplateContent> byLocale = contents.get(channel);
        return byLocale == null ? null : byLocale.get(locale);
    }

    /**
     * 选择渲染使用的语言：接收人的语言在已选语言中时使用该语言，否则使用默认语言
     *
     * @param locale 接收人的语言，可为空
     * @return {@link String} 使用的语言
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public String localeFor(String locale) {
        return locale != null && locales.contains(locale) ? locale : defaultLocale;
    }
}
