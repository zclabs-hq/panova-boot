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

package cn.zclabs.panova.modules.system.controller.vo.user.role;

import cn.zclabs.panova.infrastructure.sensitive.Sensitive;
import cn.zclabs.panova.infrastructure.sensitive.SensitiveType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 用户角色关联分页响应对象（含用户详情）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@Setter
@Schema(title = "用户角色关联分页响应", description = "接口返回的用户角色关联分页，其中含用户详情。")
public class SysUserRolePageVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 6284910573826405817L;

    /**
     * 关联ID
     */
    @Schema(title = "关联 ID", description = "当前关联记录的唯一标识。", example = "1925334124419710977")
    private Long id;

    /**
     * 用户ID
     */
    @Schema(title = "用户 ID", description = "用于标识用户的唯一编号。", example = "1925334124419710978")
    private Long userId;

    /**
     * 角色ID
     */
    @Schema(title = "角色 ID", description = "用于标识角色的唯一编号。", example = "1925334124419710979")
    private Long roleId;

    /**
     * 账号
     */
    @Schema(title = "账号", description = "用户登录系统时使用的账号。", example = "admin")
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

}
