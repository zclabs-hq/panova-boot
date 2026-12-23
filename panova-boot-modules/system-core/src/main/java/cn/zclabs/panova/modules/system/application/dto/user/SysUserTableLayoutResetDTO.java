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

package cn.zclabs.panova.modules.system.application.dto.user;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.io.Serial;
import java.io.Serializable;

/**
 * 重置当前工作区下的单表列布局请求
 *
 * @param tableKey 表格稳定标识
 * @param version  乐观锁版本号，必须回传已确认的非负整数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
@Schema(title = "当前用户表格列布局重置请求", description = "清空当前工作区指定表格的列布局并保留行记录与版本号。")
public record SysUserTableLayoutResetDTO(
    @NotBlank(message = "{system.table-filter.validation.table-key.configure.required}")
    @Size(max = 128, message = "{system.table-filter.validation.table-key.max-length}")
    @Schema(title = "表格标识", description = "用于区分业务表格的稳定标识。")
    String tableKey,
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "版本号", description = "已确认的列布局行版本号。", example = "0")
    Integer version
) implements Serializable {

    @Serial
    private static final long serialVersionUID = 5820193746152839401L;
}
