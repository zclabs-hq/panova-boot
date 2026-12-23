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

package cn.zclabs.panova.modules.system.controller.vo.identity;

import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;

/**
 * 当前用户自己的完整邮箱或手机号
 *
 * @param identityType 登录方式
 * @param value        完整地址，未绑定时为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-07
 */
@Builder
@Schema(title = "完整地址", description = "当前用户自己的完整邮箱或手机号，供个人中心点眼睛图标查看。")
public record SysIdentityValueVO(
    @Schema(title = "登录方式", example = "PHONE") IdentityType identityType,
    @Schema(title = "完整地址", example = "+8613800138000") String value) implements Serializable {

    @Serial
    private static final long serialVersionUID = 3381042975516284769L;
}
