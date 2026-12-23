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

package cn.zclabs.panova.modules.system.application.dto.dashboard;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;

import java.io.Serial;
import java.io.Serializable;

/**
 * 重置个人工作台布局请求参数
 *
 * @param version 已保存布局时传非负整数，尚未保存过布局时传 {@code null}
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
@Schema(title = "重置工作台布局请求", description = "清空当前工作区的个人工作台自定义布局。")
public record SysUserDashboardLayoutResetDTO(
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "版本号", description = "乐观锁版本号；已有自定义布局时回传版本号，未保存过布局时传 null。", example = "0", nullable = true)
    Integer version
) implements Serializable {

    @Serial
    private static final long serialVersionUID = 2948173650283746192L;
}
