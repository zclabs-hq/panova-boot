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

package cn.zclabs.panova.modules.system.controller.vo.user;

import cn.zclabs.panova.common.core.BaseVO;
import cn.zclabs.panova.infrastructure.sensitive.Sensitive;
import cn.zclabs.panova.infrastructure.sensitive.SensitiveType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.time.Instant;

/**
 * 系统用户响应对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@SuperBuilder
@Schema(title = "系统用户", description = "系统用户的账号、基础资料、状态和审计信息。")
public class SysUserVO extends BaseVO {

    @Serial
    private static final long serialVersionUID = 7234916480312957843L;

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
     * 状态：0-禁用 1-启用
     */
    @Schema(title = "状态", description = "状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status;

    /**
     * 最后登录IP
     */
    @Schema(title = "最后登录 IP", description = "用户最近一次成功登录时的客户端 IP 地址。", example = "127.0.0.1")
    private String lastLoginIp;

    /**
     * 最后登录时间
     */
    @Schema(title = "最后登录时间", description = "用户最近一次成功登录的时间。", example = "2026-04-30T02:00:00Z")
    private Instant lastLoginTime;

    /**
     * 最后修改密码时间
     */
    @Schema(title = "最后修改密码时间", description = "用户最近一次成功修改密码的时间。", example = "2026-04-30T02:00:00Z")
    private Instant lastPasswordUpdateTime;

    /**
     * 该账号加入的活跃租户数；仅平台用户分页有效，用于前端决定是否展示“查看所属租户”，其余查询为默认 0
     * 用基础类型 {@code long} 以便序列化为数字（框架仅对包装类型 {@code Long} 做 ID 转字符串处理）
     */
    @Schema(title = "加入的活跃租户数", description = "加入的活跃租户数（仅平台用户分页有效）。", example = "2")
    private long joinedTenantCount;

    /**
     * 是否为平台用户（持有平台角色绑定）
     * 仅平台用户分页有效，用于前端对非平台用户隐藏平台角色分配入口，其余查询为默认 false
     */
    @Schema(title = "平台用户标记", description = "是否为平台用户（持有平台角色，仅平台用户分页有效）。", example = "true")
    private boolean platformRoleFlag;

    /**
     * 是否为共享账号：还加入了其他租户，或持有平台角色
     * 仅租户用户分页有效，共享账号的资料和密码不能由当前租户修改，前端据此禁用编辑和重置密码；其余查询为默认 false
     */
    @Schema(title = "共享账号标记", description = "账号是否还属于其他租户或平台（仅租户用户分页有效）。", example = "false")
    private boolean sharedAccountFlag;

    /**
     * 当前租户的成员状态：0-禁用 1-启用
     * 仅租户用户分页有效，租户内启停只改成员关系，前端按该字段展示和切换；其余查询为 null
     */
    @Schema(title = "成员状态", description = "成员在当前租户的状态（仅租户用户分页有效）。", example = "1")
    private Integer memberStatus;

}
