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

import cn.zclabs.panova.modules.system.domain.constants.SystemTableKeys;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 查询一张表格的筛选字段候选
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
@Getter
@Setter
@Schema(title = "筛选字段候选查询请求", description = "查询时用于筛选筛选字段候选查询请求。")
public class SysTableFilterFieldCandidateQueryDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 7212150596775506563L;

    /**
     * 后端注册的表格标识
     */
    @NotBlank(message = "{system.table-filter.validation.table-key.configure.required}")
    @Size(max = 128, message = "{system.table-filter.validation.table-key.shorten}")
    @Schema(title = "表格标识", description = "用于区分业务表格的稳定标识。", example = SystemTableKeys.PLATFORM_USER)
    private String tableKey;
}
