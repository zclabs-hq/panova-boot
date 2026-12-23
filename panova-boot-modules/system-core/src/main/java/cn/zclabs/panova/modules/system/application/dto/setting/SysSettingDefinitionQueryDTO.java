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

import cn.zclabs.panova.common.core.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 设置项定义分页查询请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Getter
@Setter
@Schema(title = "设置项定义分页查询请求", description = "用于按条件分页查询设置项定义列表。")
public class SysSettingDefinitionQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = 739410484246726783L;

    /**
     * 设置 key（模糊匹配）
     */
    @Schema(title = "设置 key", description = "按设置 key筛选，支持模糊匹配。", example = "tenant")
    private String settingKey;

    /**
     * 设置分组
     */
    @Schema(title = "设置分组", description = "查询时用于筛选设置分组。", example = "tenant.security")
    private String settingGroup;

    /**
     * 状态：0-禁用 1-启用
     */
    @Schema(title = "状态", description = "状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status;
}
