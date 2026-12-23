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

package cn.zclabs.panova.modules.system.application.dto.recyclebin;

import cn.zclabs.panova.common.core.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 回收站分页查询参数
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Getter
@Setter
@Schema(title = "回收站查询参数", description = "按业务类型、单据编号或标题关键字、删除人及状态筛选当前工作区回收站记录。")
public class SysRecycleBinQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = -2749103846251930482L;

    /**
     * 业务类型编码，如 sales.order、system.announcement
     */
    @Schema(description = "业务类型编码")
    private String bizType;

    /**
     * 单据编号或标题关键字
     */
    @Schema(description = "单据编号或标题关键字")
    private String keyword;

    /**
     * 删除人名称关键字
     */
    @Schema(description = "删除人名称关键字")
    private String deletedByName;

    /**
     * 回收站状态码：0 可恢复，1 已恢复，2 已彻底清理；为空时查询全部状态
     */
    @Schema(description = "回收站状态码：0 可恢复，1 已恢复，2 已彻底清理")
    private Integer status;
}
