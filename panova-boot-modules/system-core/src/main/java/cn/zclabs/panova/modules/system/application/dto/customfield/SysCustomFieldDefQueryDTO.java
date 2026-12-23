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

package cn.zclabs.panova.modules.system.application.dto.customfield;

import cn.zclabs.panova.common.core.PageQuery;
import cn.zclabs.panova.modules.system.api.enums.CustomFieldType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 自定义字段定义分页查询请求
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Getter
@Setter
@Schema(title = "自定义字段分页查询", description = "按实体编码、字段键、名称、类型和状态筛选自定义字段定义。")
public class SysCustomFieldDefQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = -3112725021329624894L;

    /**
     * 业务实体编码
     */
    @Schema(title = "业务实体编码", description = "按实体编码精确筛选。", example = "sales.order")
    private String entityCode;

    /**
     * 字段键
     */
    @Schema(title = "字段键", description = "按字段键模糊筛选。", example = "season")
    private String fieldKey;

    /**
     * 字段展示名称
     */
    @Schema(title = "字段名称", description = "按展示名称模糊筛选。", example = "季节")
    private String label;

    /**
     * 字段类型
     */
    @Schema(title = "字段类型", description = "按字段类型精确筛选。", example = "TEXT")
    private CustomFieldType fieldType;

    /**
     * 状态，0 停用，1 启用
     */
    @Schema(title = "状态", description = "0 停用，1 启用。", example = "1")
    private Integer status;
}
