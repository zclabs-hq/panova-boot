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

import cn.zclabs.panova.common.enums.MessageChannel;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.io.Serial;
import java.io.Serializable;

/**
 * 用示例值预览编辑中的内容，不需要先保存；变量范围与编辑时相同
 *
 * @param templateId 编辑中的模板，取使用它的全部场景共同声明的变量；新建时为空
 * @param sceneCode  新建模板所属的场景，取该场景声明的变量；编辑已有模板时不传
 * @param channel    渠道
 * @param locale     语言
 * @param title      标题；邮件为主题
 * @param body       正文
 * @param preview    短信预览文案
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Schema(title = "预览模板请求", description = "用变量示例值渲染编辑中的内容，不保存。")
public record SysMessageTemplatePreviewDTO(
    @Schema(title = "模板 ID", description = "编辑已有模板时传入。") Long templateId,
    @Schema(title = "场景编码", description = "新建模板时传入。", example = "sales.order.approved") String sceneCode,
    @NotNull(message = "{message.validation.channel.required}")
    @Schema(title = "渠道") MessageChannel channel,
    @NotBlank(message = "{message.validation.locale.required}")
    @Schema(title = "语言", example = "zh-CN") String locale,
    @Schema(title = "标题") String title,
    @Schema(title = "正文") String body,
    @Schema(title = "短信预览文案") String preview)
    implements Serializable {

    @Serial
    private static final long serialVersionUID = 4180257369914320658L;

}
