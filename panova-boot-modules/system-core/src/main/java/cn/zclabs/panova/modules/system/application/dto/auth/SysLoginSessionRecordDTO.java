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

package cn.zclabs.panova.modules.system.application.dto.auth;

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.modules.system.api.enums.LoginDevice;
import lombok.Builder;

/**
 * 登录时需要保存的数据；令牌明文只用来算哈希，不写入数据库
 *
 * @param userId            登录用户ID
 * @param sessionContext    会话信息，用于确定登录身份、租户和租户成员
 * @param accessTokenValue  Sa-Token 访问令牌明文，仅用于计算哈希值
 * @param refreshTokenValue 刷新令牌明文，仅用于计算哈希值
 * @param device            登录端类型，认证入口已按 {@code LoginDevice.ofOrDefault} 补齐，不为空
 * @param rememberMe        是否记住登录，由认证流程按登录端和平台策略确定
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
@Builder
public record SysLoginSessionRecordDTO(Long userId, UserContext.Session sessionContext, String accessTokenValue,
                                       String refreshTokenValue, LoginDevice device, boolean rememberMe) {
}
