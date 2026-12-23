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

package cn.zclabs.panova.modules.system.application.dto.setting;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.io.Serial;
import java.io.Serializable;

/**
 * 租户设置组恢复继承请求，按原覆盖记录 ID 和版本清除当前作用域覆盖值
 *
 * @param settingKey 设置组稳定编码
 * @param id         预期覆盖记录 ID
 * @param version    预期覆盖记录乐观锁版本
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
@Schema(title = "设置组恢复继承请求", description = "用于提交待恢复继承的设置组编码及原覆盖记录 ID 与版本号。")
public record SysSettingValueRestoreDTO(
    @NotBlank(message = "{system.setting.validation.setting-key.inherit-reset.required}")
    @Schema(title = "设置组编码", description = "待恢复继承的设置组稳定编码。")
    String settingKey,
    @NotNull(message = "{common.validation.value.required}")
    @Schema(title = "设置值 ID", description = "预期覆盖记录主键 ID。")
    Long id,
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "设置值版本", description = "预期覆盖记录乐观锁版本号。", example = "0")
    Integer version)
    implements Serializable {

    @Serial
    private static final long serialVersionUID = 3174920815638492017L;

}
