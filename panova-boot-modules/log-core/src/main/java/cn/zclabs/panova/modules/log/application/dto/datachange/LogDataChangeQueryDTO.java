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

package cn.zclabs.panova.modules.log.application.dto.datachange;

import cn.zclabs.panova.modules.log.application.dto.LogQueryDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 数据变更日志查询条件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
@Getter
@Setter
@Schema(title = "数据变更日志查询条件", description = "数据变更日志查询条件。")
public class LogDataChangeQueryDTO extends LogQueryDTO {

    @Serial
    private static final long serialVersionUID = -1030008728611078073L;

    /**
     * 物理表名
     */
    @Schema(title = "物理表名", description = "按 table_name 精确匹配。", example = "sys_user")
    private String tableName;

    /**
     * 主键
     */
    @Schema(title = "记录 ID", description = "被变更记录的主键，配合表名按 row_id 精确匹配。", example = "1001")
    private String rowId;


}
