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

package cn.zclabs.panova.modules.system.domain.valueobject;

import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 模板中单渠道、单语言的内容
 * 站内信和邮件使用标题正文，短信使用预览文案和服务商配置
 *
 * @param title                标题；邮件为主题，纯文本、不能换行
 * @param body                 正文；站内信为纯文本，邮件为清洗后的 HTML
 * @param editorDocument       邮件正文的 Tiptap 文档，只用于继续编辑，发送时不读取
 * @param preview              短信预览文案
 * @param providerTemplateCode 短信服务商审核通过的模板编号
 * @param signName             短信签名
 * @param paramMapping         短信服务商参数名到场景变量名的对应关系
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Builder(toBuilder = true)
public record MessageTemplateContent(String title, String body, Map<String, Object> editorDocument,
                                     String preview, String providerTemplateCode, String signName,
                                     Map<String, String> paramMapping) implements Serializable {

    @Serial
    private static final long serialVersionUID = 3480216671961881211L;

    /**
     * 参数映射为空时视为没有映射，键或值为空的项丢弃
     *
     * @param title                标题
     * @param body                 正文
     * @param editorDocument       Tiptap 文档
     * @param preview              短信预览文案
     * @param providerTemplateCode 服务商模板编号
     * @param signName             短信签名
     * @param paramMapping         参数映射
     */
    public MessageTemplateContent {
        paramMapping = paramMapping == null ? Map.of() : paramMapping.entrySet().stream()
            .filter(entry -> entry.getKey() != null && entry.getValue() != null)
            .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    /**
     * 标题和正文，用于站内信和邮件
     *
     * @param title 标题
     * @param body  正文
     * @return {@link MessageTemplateContent} 内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public static MessageTemplateContent of(String title, String body) {
        return MessageTemplateContent.builder()
            .title(title)
            .body(body)
            .build();
    }

    /**
     * 替换邮件正文，其余字段不变
     *
     * @param newBody 新正文
     * @return {@link MessageTemplateContent} 新内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public MessageTemplateContent withBody(String newBody) {
        return toBuilder()
            .body(newBody)
            .build();
    }
}
