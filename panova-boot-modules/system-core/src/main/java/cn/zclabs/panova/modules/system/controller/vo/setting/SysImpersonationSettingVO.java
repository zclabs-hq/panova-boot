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

package cn.zclabs.panova.modules.system.controller.vo.setting;

import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;

/**
 * 平台代入安全策略结果：返回代入令牌有效时长（分钟）
 *
 * @param tokenTtlMinutes 代入令牌有效时长（分钟）
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
@Schema(title = "平台代入安全策略结果", description = "接口返回的平台代入安全策略。")
public record SysImpersonationSettingVO(
    int tokenTtlMinutes) implements Serializable {

    @Serial
    private static final long serialVersionUID = -7505133625053716974L;

}
