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

package cn.zclabs.panova.modules.system.application.dto.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 退出登录请求对象：可选传入刷新令牌以主动吊销对应记录，未传入时仅清理当前访问令牌与用户缓存
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
@Getter
@Setter
@Schema(title = "退出登录请求", description = "用于退出当前会话，并可同时吊销指定刷新令牌。")
public class SysAuthLogoutDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -5306081521900068477L;

    /**
     * 刷新令牌（可选，若传入则一并吊销该 刷新令牌）
     */
    @Schema(title = "刷新令牌", description = "Refresh Token（可选，若传入则一并吊销该 Refresh Token）。", example = "abc123def456")
    private String refreshToken;
}
