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

import cn.zclabs.panova.common.core.BaseVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;

/**
 * 设置取值响应对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Getter
@Setter
@SuperBuilder
@Schema(title = "设置取值", description = "平台或租户范围内保存的一条设置值。")
public class SysSettingValueVO extends BaseVO {

    @Serial
    private static final long serialVersionUID = 9213847502938176412L;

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
     * 设置 key
     */
    @Schema(title = "设置 key", description = "用于唯一识别设置项的稳定键。")
    private String settingKey;

    /**
     * 取值字符串
     */
    @Schema(title = "取值字符串", description = "设置项保存的原始字符串值。")
    private String settingValue;

    /**
     * 状态
     */
    @Schema(title = "状态", description = "状态：0 表示禁用，1 表示启用。")
    private Integer status;
}
