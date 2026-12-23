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

package cn.zclabs.panova.modules.system.application.dto.table.filter;

import cn.zclabs.panova.common.core.PageQuery;
import cn.zclabs.panova.modules.system.domain.constants.SystemTableKeys;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 筛选字段配置分页条件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
@Getter
@Setter
@Schema(title = "筛选字段配置分页条件", description = "查询时用于筛选筛选字段配置分页条件。")
public class SysTableFilterFieldQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = 8618279405747142866L;

    /**
     * 表格标识
     */
    @Schema(title = "表格标识", description = "用于区分业务表格的稳定标识。", example = SystemTableKeys.PLATFORM_USER)
    @Size(max = 128, message = "{system.table-filter.validation.table-key.query.max-length}")
    private String tableKey;

    /**
     * 展示名称搜索词
     */
    @Schema(title = "展示名称搜索词", description = "查询时用于筛选展示名称搜索词。", example = "账号")
    private String fieldName;

    /**
     * 筛选启停
     */
    @Schema(title = "筛选启停", description = "筛选启停：0 表示否，1 表示是。", example = "1")
    private Integer filterActive;
}
