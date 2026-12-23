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
 * 用户更新请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@Schema(title = "用户更新请求", description = "用于提交用户的更新信息。")
public class SysUserUpdateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 7582559928961598377L;

    /**
     * 用户ID
     */
    @NotNull(message = "{system.user.validation.id.required}")
    @Schema(title = "用户 ID", description = "用于标识用户的唯一编号。", example = "1")
    private Long id;

    /**
     * 版本号
     */
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "版本号", description = "更新数据时携带的乐观锁版本号，用于识别并发修改。", example = "1")
    private Integer version;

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
    private Integer gender;

    /**
     * 状态：0-禁用 1-启用
     */
    @Schema(title = "状态", description = "状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status;
}
