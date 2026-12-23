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

package cn.zclabs.panova.modules.system.controller.vo.tenant;

import cn.zclabs.panova.common.core.BaseVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;

/**
 * 租户成员响应对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@SuperBuilder
@Schema(title = "租户成员", description = "用户与租户之间的成员关系及启用状态。")
public class SysTenantUserVO extends BaseVO {

    @Serial
    private static final long serialVersionUID = 9123745182937402713L;

    /**
     * 租户ID
     */
    @Schema(title = "租户 ID", description = "用于标识租户的唯一编号。")
    private Long tenantId;

    /**
     * 用户ID
     */
    @Schema(title = "用户 ID", description = "用于标识用户的唯一编号。")
    private Long userId;

    /**
     * 成员状态：0-禁用 1-启用
     */
    @Schema(title = "成员状态", description = "成员状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status;

    /**
     * 当前工作组织ID
     */
    @Schema(title = "当前工作组织 ID", description = "用于标识当前工作组织的唯一编号。")
    private Long currentOrgId;

    /**
     * 当前工作部门ID
     */
    @Schema(title = "当前工作部门 ID", description = "用于标识当前工作部门的唯一编号。")
    private Long currentDeptId;

    /**
     * 当前工作岗位ID
     */
    @Schema(title = "当前工作岗位 ID", description = "用于标识当前工作岗位的唯一编号。")
    private Long currentPositionId;
}
