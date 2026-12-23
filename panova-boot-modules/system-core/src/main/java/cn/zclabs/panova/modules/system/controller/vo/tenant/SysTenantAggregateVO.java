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

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

/**
 * 租户聚合详情响应对象（平台后台租户概览使用）：一次返回租户基本信息、成员数与管理员（所有者）信息
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Getter
@Setter
@Builder
@Schema(title = "租户聚合详情", description = "租户主档、成员统计和管理员信息的聚合结果。")
public class SysTenantAggregateVO implements Serializable {

    @Serial
    private static final long serialVersionUID = -6531209847362514098L;

    /**
     * 租户基本信息
     */
    @Schema(title = "租户主档基本信息", description = "租户主档中的名称、编码、状态和订阅信息。")
    private SysTenantVO tenant;

    /**
     * 活跃成员数（sys_tenant_user 中状态启用的成员）
     */
    @Schema(title = "活跃成员数", description = "租户中当前处于启用状态的成员数量。", example = "12")
    private long memberCount;

    /**
     * 租户管理员（所有者）信息；所有者缺失时为 {@code null}
     */
    @Schema(title = "租户管理员", description = "接口返回的租户管理员（所有者）信息。")
    private Admin admin;

    /**
     * 租户管理员摘要：所有者建租时绑定到该租户独有的 {@code TENANT_ADMIN} 角色，故 {@code roleCode} 恒为 TENANT_ADMIN
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @Getter
    @Setter
    @Builder
    @Schema(name = "SysTenantAggregateVO.Admin", title = "租户管理员摘要", description = "租户管理员的账号、姓名和最近登录信息。")
    public static class Admin implements Serializable {

        @Serial
        private static final long serialVersionUID = 4820917365142098763L;

        /**
         * 管理员用户 ID
         */
        @Schema(title = "管理员用户 ID", description = "用于标识管理员用户的唯一编号。", example = "1888888888888888888")
        private Long userId;

        /**
         * 登录账号
         */
        @Schema(title = "登录账号", description = "用户登录系统时使用的账号。", example = "tenant_owner")
        private String account;

        /**
         * 真实姓名
         */
        @Schema(title = "真实姓名", description = "用户在系统中登记的真实姓名。", example = "张三")
        private String realName;

        /**
         * 角色编码（租户所有者恒为 TENANT_ADMIN）
         */
        @Schema(title = "角色编码", description = "用于识别角色的业务编码。", example = "TENANT_ADMIN")
        private String roleCode;

        /**
         * 最近登录时间
         */
        @Schema(title = "最近登录时间", description = "租户管理员最近一次成功登录的时间。", example = "2026-06-30T02:00:00Z")
        private Instant lastLoginTime;
    }
}
