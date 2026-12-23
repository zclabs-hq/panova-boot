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

package cn.zclabs.panova.modules.system.controller.vo.message;

import cn.zclabs.panova.common.enums.MessageChannel;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;

/**
 * 模板预览结果，与实际发送使用同一渲染流程
 *
 * @param channel   渠道
 * @param locale    语言
 * @param title     渲染后的标题；邮件为主题，站内信按上限截断
 * @param body      渲染后的正文；站内信按上限截断，邮件为套用布局后的完整 HTML
 * @param preview   渲染后的短信预览文案
 * @param length    字数：站内信为正文字数，短信为预览文案字数
 * @param segments  短信计费条数，其他渠道为 0
 * @param truncated 站内信标题或正文是否被截断
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Builder
@Schema(title = "模板预览结果")
public record SysMessageTemplatePreviewVO(
    @Schema(title = "渠道") MessageChannel channel,
    @Schema(title = "语言") String locale,
    @Schema(title = "标题") String title,
    @Schema(title = "正文") String body,
    @Schema(title = "短信预览文案") String preview,
    @Schema(title = "字数") int length,
    @Schema(title = "短信计费条数") int segments,
    @Schema(title = "是否被截断") boolean truncated)
    implements Serializable {

    @Serial
    private static final long serialVersionUID = -5938102746635017284L;

}
