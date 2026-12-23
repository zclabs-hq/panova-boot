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

import cn.zclabs.panova.infrastructure.sensitive.Sensitive;
import cn.zclabs.panova.infrastructure.sensitive.SensitiveType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

/**
 * 租户成员及其用户资料，供租户详情用户列表渲染
 * {@code id} 为成员关系主键（成员维护定位用），其余为 {@code sys_user} 冗余资料列与成员状态
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-07
 */
@Getter
@Setter
@Schema(title = "租户用户", description = "租户成员对应的用户资料和成员状态。")
public class SysTenantUserProfileVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 5827134960482137509L;

    /**
     * 成员关系ID（sys_tenant_user.id），成员维护（移除 / 启停）以此定位
     */
    @Schema(title = "成员关系 ID", description = "用于标识成员关系的唯一编号。", example = "1888888888888888888")
    private Long id;

    /**
     * 租户ID
     */
    @Schema(title = "租户 ID", description = "用于标识租户的唯一编号。", example = "1888888888888888888")
    private Long tenantId;

    /**
     * 用户ID
     */
    @Schema(title = "用户 ID", description = "用于标识用户的唯一编号。", example = "1888888888888888888")
    private Long userId;

    /**
     * 登录账号
     */
    @Schema(title = "登录账号", description = "用户登录系统时使用的账号。", example = "admin")
    private String account;

    /**
     * 昵称
     */
    @Schema(title = "昵称", description = "用户在系统中展示的昵称。", example = "超级管理员")
    private String nickname;

    /**
     * 真实姓名
     */
    @Schema(title = "真实姓名", description = "用户在系统中登记的真实姓名。", example = "张三")
    private String realName;

    /**
     * 邮箱
     */
    @Sensitive(type = SensitiveType.EMAIL)
    @Schema(title = "邮箱", description = "用户在系统中登记的电子邮箱地址。", example = "admin@example.com")
    private String email;

    /**
     * 手机号
     */
    @Sensitive(type = SensitiveType.PHONE)
    @Schema(title = "手机号", description = "用户在系统中登记的手机号码。", example = "13800138000")
    private String phone;

    /**
     * 头像地址
     */
    @Schema(title = "头像地址", description = "用户头像图片的访问地址。", example = "https://cdn.example.com/avatar/default.png")
    private String avatar;

    /**
     * 性别：0-未知 1-男 2-女
     */
    @Schema(title = "性别", description = "性别：0 表示未知，1 表示男，2 表示女。", example = "1")
    private Integer gender;

    /**
     * 用户全局状态：0-禁用 1-启用（sys_user.status）
     */
    @Schema(title = "用户全局状态", description = "用户全局状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer userStatus;

    /**
     * 成员状态：0-禁用 1-启用（sys_tenant_user.status，仅约束该用户在本租户内是否可用）
     */
    @Schema(title = "成员状态", description = "成员状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer memberStatus;

    /**
     * 最后登录时间
     */
    @Schema(title = "最后登录时间", description = "用户最近一次成功登录的时间。", example = "2026-06-30T02:00:00Z")
    private Instant lastLoginTime;

    /**
     * 加入租户时间（sys_tenant_user.created_at）
     */
    @Schema(title = "加入租户时间", description = "用户成为该租户成员的时间。", example = "2026-06-28T02:00:00Z")
    private Instant joinedAt;
}
