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

package cn.zclabs.panova.modules.system.application.dto.tenant;

import cn.zclabs.panova.common.core.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 租户用户（成员 + 用户资料）分页查询请求对象
 * 平台身份按 {@code tenantId} 查询指定租户，租户身份忽略该参数，只查询当前租户以防越权
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-07
 */
@Getter
@Setter
@Schema(title = "租户用户分页查询请求", description = "用于按条件分页查询租户用户列表。")
public class SysTenantUserProfileQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = -3979576019315111740L;

    /**
     * 租户ID：以平台身份登录并查看指定租户成员时必填；以租户身份登录时固定使用当前租户，这个参数不生效
     */
    @Schema(title = "租户 ID", description = "平台工作区需指定租户；租户工作区始终使用当前租户，提交值不会改变查询范围。", example = "1888888888888888888")
    private Long tenantId;

    /**
     * 账号（模糊匹配）
     */
    @Schema(title = "账号", description = "按账号筛选，支持模糊匹配。", example = "Zhang")
    private String account;

    /**
     * 昵称（模糊匹配）
     */
    @Schema(title = "昵称", description = "按昵称筛选，支持模糊匹配。", example = "小张")
    private String nickname;

    /**
     * 真实姓名（模糊匹配）
     */
    @Schema(title = "真实姓名", description = "按真实姓名筛选，支持模糊匹配。", example = "张")
    private String realName;

    /**
     * 手机号（精确匹配，与用户列表的查询方式一致）
     */
    @Schema(title = "手机号", description = "按手机号进行精确筛选。", example = "13800138000")
    private String phone;

    /**
     * 成员状态：0-禁用 1-启用（对应 sys_tenant_user.status）
     */
    @Schema(title = "成员状态", description = "成员状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status;
}
