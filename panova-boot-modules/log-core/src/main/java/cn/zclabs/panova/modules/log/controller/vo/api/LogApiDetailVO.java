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

package cn.zclabs.panova.modules.log.controller.vo.api;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;

/**
 * 接口日志详情
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Schema(title = "接口日志详情", description = "接口日志详情。")
public class LogApiDetailVO extends LogApiVO {

    @Serial
    private static final long serialVersionUID = -8530341570121617717L;

    /**
     * 请求头 jsonb 原文
     */
    @Schema(title = "请求头", description = "白名单请求头 jsonb 原文。")
    private String requestHeaders;

    /**
     * 查询参数 jsonb 原文
     */
    @Schema(title = "查询参数", description = "查询参数 jsonb 原文。")
    private String queryParams;

    /**
     * 请求正文
     */
    @Schema(title = "请求正文", description = "脱敏后的请求正文。")
    private String requestBody;

    /**
     * 响应头 jsonb 原文
     */
    @Schema(title = "响应头", description = "白名单响应头 jsonb 原文。")
    private String responseHeaders;

    /**
     * 响应正文
     */
    @Schema(title = "响应正文", description = "脱敏后的响应正文。")
    private String responseBody;

    /**
     * 采集元数据 jsonb 原文
     */
    @Schema(title = "采集元数据", description = "采集元数据 jsonb 原文。")
    private String capture;

    /**
     * 代入时被代入成员的姓名，从 context 中取出；未代入或旧记录没有记下姓名时为空
     */
    @Schema(title = "代入成员", description = "代入时被代入成员的姓名，未代入时为空。")
    private String effectiveUserName;

    /**
     * 执行上下文
     */
    @Schema(title = "执行上下文")
    private String context;
}
