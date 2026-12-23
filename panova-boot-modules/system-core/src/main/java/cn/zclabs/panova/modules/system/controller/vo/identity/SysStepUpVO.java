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

package cn.zclabs.panova.modules.system.controller.vo.identity;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;

/**
 * 验证身份结果
 *
 * @param stepUpToken      身份验证令牌，绑定、换绑和解绑时提交
 * @param expiresInSeconds 剩余有效秒数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-07
 */
@Builder
@Schema(title = "验证身份结果", description = "验证身份后签发的令牌，绑定当前用户和登录会话，有效期内可以连续完成多项操作。")
public record SysStepUpVO(
    @Schema(title = "身份验证令牌", example = "9b2f6a0c4d1e4f7a8b3c5d6e7f809a1b") String stepUpToken,
    @Schema(title = "剩余有效秒数", example = "600") long expiresInSeconds) implements Serializable {

    @Serial
    private static final long serialVersionUID = 8125047693351902846L;
}
