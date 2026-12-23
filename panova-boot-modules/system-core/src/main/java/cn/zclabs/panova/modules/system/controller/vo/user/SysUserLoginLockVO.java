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

import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;

/**
 * 用户某个登录方式的登录锁定状态
 *
 * @param identityType         登录方式，账号、邮箱或手机号
 * @param failureCount         连续失败次数，没有记录或已过期时为 0
 * @param lockRemainingSeconds 剩余锁定秒数，未锁定时为 0
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-14
 */
@Builder
@Schema(title = "登录锁定状态", description = "账号、邮箱、手机号各自的连续失败次数和剩余锁定时长。")
public record SysUserLoginLockVO(
    @Schema(title = "登录方式", example = "ACCOUNT") IdentityType identityType,
    @Schema(title = "连续失败次数", description = "登录成功后清零，没有新的失败时按锁定策略的保留时长过期。", example = "5")
    long failureCount,
    @Schema(title = "剩余锁定秒数", description = "未锁定时为 0。", example = "900") long lockRemainingSeconds) implements Serializable {

    /**
     * 序列化版本号
     */
    @Serial
    private static final long serialVersionUID = 8992169296324694863L;
}
