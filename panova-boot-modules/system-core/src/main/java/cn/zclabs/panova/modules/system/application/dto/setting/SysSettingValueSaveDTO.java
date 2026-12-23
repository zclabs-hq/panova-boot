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
import jakarta.validation.constraints.NotEmpty;

import java.io.Serial;
import java.io.Serializable;
import java.util.Map;

/**
 * 设置组统一保存请求；具体字段形状由 {@code settingKey} 对应的注册类型决定
 *
 * @param settingKey        设置组稳定编码
 * @param value             该设置组的完整字段对象
 * @param id                当前作用域已保存的设置值 ID，首次覆盖传空
 * @param version           当前作用域已保存的设置值版本，首次覆盖传空
 * @param definitionVersion 设置定义记录版本（租户保存必传）
 * @param inheritedId       继承来源（平台）设置值 ID，无平台覆盖或独立策略传空
 * @param inheritedVersion  继承来源（平台）设置值版本，无平台覆盖或独立策略传空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Schema(title = "设置组保存请求", description = "提交设置组的最新取值和对应的版本号。")
public record SysSettingValueSaveDTO(
    @NotBlank(message = "{system.setting.validation.setting-key.value.required}") String settingKey,
    @NotEmpty(message = "{system.setting.validation.value.required}") Map<String, Object> value,
    @Schema(title = "设置值 ID", description = "当前作用域已有覆盖行 ID，首次保存为空。") Long id,
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "设置值版本", description = "当前作用域已有覆盖行版本号，首次保存为空。") Integer version,
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "定义版本", description = "读取设置时取得的设置定义版本号。") Integer definitionVersion,
    @Schema(title = "继承源 ID", description = "租户继承的平台设置值记录 ID，无平台覆盖或独立策略时为空。") Long inheritedId,
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "继承源版本", description = "租户继承的平台设置值记录版本号，无平台覆盖或独立策略时为空。") Integer inheritedVersion)
    implements Serializable {

    @Serial
    private static final long serialVersionUID = 8091670207752820715L;

}
