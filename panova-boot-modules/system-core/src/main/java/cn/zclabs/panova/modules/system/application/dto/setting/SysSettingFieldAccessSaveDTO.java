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

import cn.zclabs.panova.modules.system.api.enums.SettingFieldAccess;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * 字段访问策略批量保存请求
 *
 * @param settings 设置组访问策略
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Schema(title = "字段访问策略批量保存请求", description = "用于批量保存字段访问策略。")
public record SysSettingFieldAccessSaveDTO(
    @NotEmpty(message = "{system.setting.validation.settings.required}") List<@Valid Entry> settings) implements Serializable {

    @Serial
    private static final long serialVersionUID = 2221953614982772621L;

    /**
     * 单个设置组字段访问保存内容
     *
     * @param settingKey  设置组 key
     * @param fieldAccess 字段访问策略
     * @param version     设置定义版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Schema(name = "SysSettingFieldAccessSaveDTO.Entry", title = "设置组字段访问保存内容", description = "设置组内单个字段的访问策略配置。")
    public record Entry(
        @NotBlank(message = "{system.setting.validation.setting-key.field-access.required}") String settingKey,
        @NotEmpty(message = "{system.setting.validation.field-access.required}") Map<String, @NotNull SettingFieldAccess> fieldAccess,
        @NotNull(message = "{common.validation.version.required}")
        @Min(value = 0, message = "{common.validation.version.required}") Integer version) implements Serializable {

        @Serial
        private static final long serialVersionUID = 4680406130898627529L;

    }
}
