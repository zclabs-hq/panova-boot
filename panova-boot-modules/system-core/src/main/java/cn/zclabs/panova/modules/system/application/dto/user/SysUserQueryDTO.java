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

package cn.zclabs.panova.modules.system.application.dto.user;

import cn.zclabs.panova.common.core.FilterPageQuery;
import cn.zclabs.panova.infrastructure.tablefilter.TableFilterIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.time.Instant;

/**
 * 用户分页查询请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@Schema(title = "用户分页查询请求", description = "用于按条件分页查询用户列表。")
public class SysUserQueryDTO extends FilterPageQuery {

    @Serial
    private static final long serialVersionUID = -5998786507142874557L;

    /**
     * 账号（模糊匹配）
     */
    @Schema(title = "账号", description = "按账号筛选，支持模糊匹配。", example = "zhang")
    private String account;

    /**
     * 昵称
     */
    @Schema(title = "昵称", description = "用户在系统中展示的昵称。", example = "张三")
    private String nickname;

    /**
     * 真实姓名（模糊匹配）
     */
    @Schema(title = "真实姓名", description = "按真实姓名筛选，支持模糊匹配。", example = "张")
    private String realName;

    /**
     * 手机号
     */
    @Schema(title = "手机号", description = "用户在系统中登记的手机号码。", example = "13800138000")
    private String phone;

    /**
     * 组织 ID
     */
    @Schema(title = "组织", description = "用于标识组织的唯一编号。", example = "1")
    @TableFilterIgnore
    private Long orgId;

    /**
     * 部门 ID
     */
    @Schema(title = "部门", description = "用于标识部门的唯一编号。", example = "1")
    @TableFilterIgnore
    private Long deptId;

    /**
     * 账号状态：0-禁用 1-启用；只作为普通查询条件，用于挑选用户时排除平台已停用的账号；表格筛选使用成员状态
     */
    @Schema(title = "账号状态", description = "账号状态：0 表示禁用，1 表示启用。", example = "1")
    @TableFilterIgnore
    private Integer status;

    /**
     * 成员状态：0-禁用 1-启用，即该用户在当前租户的成员关系状态
     */
    @Schema(title = "成员状态", description = "成员在当前租户的状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer memberStatus;

    /**
     * 是否仅查询未分配组织的用户：0-否（默认） 1-是；取值 1 时限定当前租户成员且 {@code sys_user_org} 无记录，并忽略 {@link #orgId} 入参
     */
    @Schema(title = "只看未分配组织的用户", description = "是否只查询尚未分配组织的用户；选择是时不再应用组织筛选条件。", example = "0")
    @TableFilterIgnore
    private Integer unassigned;

    /**
     * 是否已分配部门
     */
    @Schema(title = "是否已分配部门", description = "查询时用于筛选是否已分配部门。", example = "true")
    @TableFilterIgnore
    private Boolean hasDepartment;

    /**
     * 创建时间
     */
    @Schema(title = "创建时间", description = "当前记录首次创建的时间。")
    private Instant createdAt;
}
