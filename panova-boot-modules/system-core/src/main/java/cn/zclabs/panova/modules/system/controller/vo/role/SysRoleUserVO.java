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

package cn.zclabs.panova.modules.system.controller.vo.role;

import cn.zclabs.panova.infrastructure.sensitive.Sensitive;
import cn.zclabs.panova.infrastructure.sensitive.SensitiveType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 角色授权用户视图对象：展示某角色下的授权用户列表，区分手动分配与岗位继承两种授权来源
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@Setter
@Schema(title = "角色授权用户", description = "角色已授权用户的资料和授权来源。")
public class SysRoleUserVO implements Serializable {

    @Serial
    private static final long serialVersionUID = -6482153907245381024L;

    /**
     * 用户 ID
     */
    @Schema(title = "用户 ID", description = "用于标识用户的唯一编号。", example = "1925334124419710977")
    private Long userId;

    /**
     * 登录账号
     */
    @Schema(title = "登录账号", description = "用户登录系统时使用的账号。", example = "admin")
    private String account;

    /**
     * 真实姓名
     */
    @Schema(title = "真实姓名", description = "用户在系统中登记的真实姓名。", example = "张三")
    private String realName;

    /**
     * 邮箱
     */
    @Sensitive(type = SensitiveType.EMAIL)
    @Schema(title = "邮箱", description = "用户在系统中登记的电子邮箱地址。", example = "zhangsan@example.com")
    private String email;

    /**
     * 手机号
     */
    @Sensitive(type = SensitiveType.PHONE)
    @Schema(title = "手机号", description = "用户在系统中登记的手机号码。", example = "13800138000")
    private String phone;

    /**
     * 授权来源数据字典：1 表示手动分配，2 表示岗位继承，详见
     * {@link cn.zclabs.panova.modules.system.api.enums.RoleUserSourceType}；仅返回 code，文案由前端按字典渲染
     */
    @Schema(title = "授权来源", description = "角色授权来源：1 表示手动分配，2 表示岗位继承。", example = "1")
    private Integer sourceType;

    /**
     * 岗位名称（仅 sourceType=2 时有值；手动分配时为 null）
     */
    @Schema(title = "岗位名称", description = "岗位名称（仅 sourceType=2 时有值；手动分配时为 null）。", example = "Java 工程师")
    private String positionName;
}
