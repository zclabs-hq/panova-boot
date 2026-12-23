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

package cn.zclabs.panova.modules.system.controller.vo.setting;

import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;

/**
 * 密码安全策略结果
 *
 * @param minLength               密码最小长度
 * @param requireUppercase        是否必须包含大写字母
 * @param requireLowercase        是否必须包含小写字母
 * @param requireNumber           是否必须包含数字
 * @param requireSymbol           是否必须包含特殊字符
 * @param expireDays              密码有效期天数；0 表示永不过期
 * @param expireRemindDays        密码到期前提前提醒的天数
 * @param requireChangeAfterReset 管理员重置密码后是否要求用户下次登录先修改密码
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-14
 */
@Schema(title = "密码安全策略结果", description = "接口返回的密码安全策略。")
public record SysPasswordSettingVO(
    int minLength,
    boolean requireUppercase,
    boolean requireLowercase,
    boolean requireNumber,
    boolean requireSymbol,
    int expireDays,
    int expireRemindDays,
    boolean requireChangeAfterReset) implements Serializable {

    @Serial
    private static final long serialVersionUID = -3653453487293619378L;

}
