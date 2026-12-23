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
 * 设置取值分页查询请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Getter
@Setter
@Schema(title = "设置取值分页查询请求", description = "用于按条件分页查询设置取值列表。")
public class SysSettingValueQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = -4192956975561675294L;

    /**
     * 取值归属：0-平台 1-租户
     */
    @Schema(title = "取值归属", description = "取值归属：0 表示平台，1 表示租户。", example = "1")
    private Integer scopeType;

    /**
     * 取值归属 ID
     */
    @Schema(title = "取值归属 ID", description = "用于标识取值归属的唯一编号。")
    private Long scopeId;

    /**
     * 设置 key（模糊匹配）
     */
    @Schema(title = "设置 key", description = "按设置 key筛选，支持模糊匹配。")
    private String settingKey;
}
