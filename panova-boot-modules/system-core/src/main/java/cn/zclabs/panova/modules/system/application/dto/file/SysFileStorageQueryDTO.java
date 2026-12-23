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

package cn.zclabs.panova.modules.system.application.dto.file;

import cn.zclabs.panova.common.core.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 存储配置分页查询请求
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
@Getter
@Setter
@Schema(title = "存储配置分页查询请求", description = "按名称、标识、驱动和状态筛选存储配置。")
public class SysFileStorageQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = 6012786370434612275L;

    /**
     * 名称或标识关键字
     */
    @Schema(title = "关键字", description = "同时匹配存储名称和存储标识。", example = "local")
    private String keyword;

    /**
     * 驱动标识
     */
    @Schema(title = "存储驱动", description = "存储驱动标识。", example = "s3")
    private String provider;

    /**
     * 状态
     */
    @Schema(title = "状态", description = "0 表示停用，1 表示启用。", example = "1")
    private Integer status;
}
