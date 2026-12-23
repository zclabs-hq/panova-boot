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

import cn.zclabs.panova.common.validation.InEnum;
import cn.zclabs.panova.modules.system.api.enums.UserGender;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 当前登录用户资料更新请求对象：仅含用户可自行修改的展示信息，仅包含用户可自行修改的展示资料，不含账号、密码、状态和头像；version 仅用于提交时的乐观锁校验；
 * 邮箱和手机号在账号安全中验证后才写入，不在这里修改
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-07
 */
@Getter
@Setter
@Schema(title = "当前登录用户资料更新请求", description = "用于提交当前登录用户资料的更新信息。")
public class SysUserProfileUpdateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1835364047935578496L;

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
     * 性别：0-未知 1-男 2-女
     */
    @InEnum(value = UserGender.class, message = "{system.user.validation.gender.invalid}")
    @Schema(title = "性别", description = "性别：0 表示未知，1 表示男，2 表示女。", example = "1")
    private Integer gender;

    /**
     * 账号乐观锁版本号
     */
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "版本号", description = "读取个人资料时返回的用户账号乐观锁版本号。", example = "0")
    private Integer version;
}
