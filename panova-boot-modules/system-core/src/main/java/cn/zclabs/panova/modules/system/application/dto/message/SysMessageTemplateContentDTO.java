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

package cn.zclabs.panova.modules.system.application.dto.message;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

import java.io.Serial;
import java.io.Serializable;
import java.util.Map;

/**
 * 模板中一个渠道、一种语言的内容
 *
 * @param title                标题；邮件为主题
 * @param body                 正文；邮件为 HTML，保存时清洗
 * @param editorDocument       邮件正文的 Tiptap 文档，只用于继续编辑
 * @param preview              短信预览文案
 * @param providerTemplateCode 短信服务商模板编号
 * @param signName             短信签名
 * @param paramMapping         短信服务商参数名到场景变量名的对应关系
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Schema(title = "模板内容", description = "一个渠道、一种语言的内容；各渠道只使用自己的字段。")
public record SysMessageTemplateContentDTO(
    @Schema(title = "标题", description = "站内信标题或邮件主题。") String title,
    @Schema(title = "正文", description = "站内信为纯文本，邮件为 HTML。") String body,
    @Schema(title = "编辑器文档", description = "邮件正文的 Tiptap 文档。") Map<String, Object> editorDocument,
    @Schema(title = "短信预览文案") String preview,
    @Size(max = 64, message = "{message.validation.provider-template.size}")
    @Schema(title = "服务商模板编号", example = "SMS_123456") String providerTemplateCode,
    @Size(max = 64, message = "{message.validation.sign-name.size}")
    @Schema(title = "短信签名") String signName,
    @Schema(title = "参数映射", description = "键为服务商参数名，值为场景变量名。") Map<String, String> paramMapping)
    implements Serializable {

    @Serial
    private static final long serialVersionUID = 6519034871262903471L;

}
