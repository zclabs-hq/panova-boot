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
 * 设置项定义响应对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Getter
@Setter
@SuperBuilder
@Schema(title = "设置项定义", description = "设置项的分组、敏感等级、访问策略和启用状态。")
public class SysSettingDefinitionVO extends BaseVO {

    @Serial
    private static final long serialVersionUID = -8237194012347561983L;

    /**
     * 设置 key
     */
    @Schema(title = "设置 key", description = "用于唯一识别设置项的稳定键。", example = "security.password_policy")
    private String settingKey;

    /**
     * 设置分组
     */
    @Schema(title = "设置分组", description = "设置项所属的功能分组。", example = "security")
    private String settingGroup;

    /**
     * 敏感等级
     */
    @Schema(title = "敏感等级", description = "敏感等级：0 表示普通，1 表示安全相关。", example = "1")
    private Integer sensitiveLevel;

    /**
     * 字段访问策略 JSON
     */
    @Schema(title = "字段访问策略 JSON", description = "限制设置字段读取和修改权限的策略 JSON。")
    private String fieldAccess;

    /**
     * 状态
     */
    @Schema(title = "状态", description = "状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status;
}
