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

package cn.zclabs.panova.infrastructure.security.session;

import cn.zclabs.panova.common.context.UserContext;

/**
 * 为登录拦截器提供缓存中缺少的用户信息和会话，由 system-core 从数据库读取
 * 实现只读取数据库，缓存由 {@link cn.zclabs.panova.infrastructure.security.satoken.SaTokenInterceptorConfiguration} 管理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
public interface UserContextProvider {

    /**
     * 在指定工作区重新读取用户的角色、组织、部门和岗位，结果不带会话
     *
     * @param userId   用户 ID
     * @param tenantId 工作区租户 ID，平台为 {@code null}
     * @return {@link UserContext} 不含会话的用户上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    UserContext loadUserContext(Long userId, Long tenantId);

    /**
     * 按访问令牌对应的登录或代入记录恢复会话；不能按用户现加入的租户重新选择，
     * 否则可能把已经停用或不存在的租户登录错误恢复成平台身份
     *
     * @param userId     当前登录用户 ID，用于核对会话记录是否属于本人
     * @param tokenValue 当前访问令牌
     * @return {@link UserContext.Session} 恢复后的会话
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    UserContext.Session loadSession(Long userId, String tokenValue);
}
