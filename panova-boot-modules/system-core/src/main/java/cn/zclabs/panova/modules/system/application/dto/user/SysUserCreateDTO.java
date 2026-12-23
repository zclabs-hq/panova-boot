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

import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.validation.InEnum;
import cn.zclabs.panova.modules.system.api.enums.UserGender;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 用户创建请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@Schema(title = "用户创建请求", description = "用于提交用户的创建信息。")
public class SysUserCreateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 3483340493734106720L;

    /**
     * 登录账号
     */
    @NotBlank(message = "{system.user.validation.account.required}")
    @Schema(title = "登录账号", description = "用户登录系统时使用的账号。", example = "zhangsan")
    private String account;

    /**
     * 密码（前端 SHA-256 哈希，后端 BCrypt 加密存储）
     */
    @NotBlank(message = "{system.user.validation.password.required}")
    @Schema(title = "密码", description = "创建用户时设置的初始登录密码。", example = "e10adc3949ba59abbe56e057f20f883e")
    private String password;

    /**
     * 昵称
     */
    @Schema(title = "昵称", description = "用户在系统中展示的昵称。", example = "小张")
    private String nickname;

    /**
     * 真实姓名
     */
    @Schema(title = "真实姓名", description = "用户在系统中登记的真实姓名。", example = "张三")
    private String realName;

    /**
     * 邮箱
     */
    @Schema(title = "邮箱", description = "用户在系统中登记的电子邮箱地址。", example = "zhangsan@example.com")
    private String email;

    /**
     * 手机号
     */
    @Schema(title = "手机号", description = "用户在系统中登记的手机号码。", example = "13800138000")
    private String phone;

    /**
     * 头像地址
     */
    @Schema(title = "头像地址", description = "用户头像图片的访问地址。", example = "/avatar/1.png")
    private String avatar;

    /**
     * 性别：0-未知 1-男 2-女
     */
    @InEnum(value = UserGender.class, message = "{system.user.validation.gender.invalid}")
    @Schema(title = "性别", description = "性别：0 表示未知，1 表示男，2 表示女。", example = "1")
    private Integer gender = 0;

    /**
     * 状态：0-禁用 1-启用
     */
    @Schema(title = "状态", description = "状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status = CommonStatus.ENABLED.getCode();
}
