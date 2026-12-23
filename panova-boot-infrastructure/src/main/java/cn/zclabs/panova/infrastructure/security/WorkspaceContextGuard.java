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

package cn.zclabs.panova.infrastructure.security;

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.exception.BizException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 当前请求工作区断言
 * <p>
 * 依据 {@link UserContextHolder#session()} 断言当前工作区，失败时记录用户与租户信息
 * 只接受平台或租户工作区，不校验登录态、租户成员资格或数据范围
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class WorkspaceContextGuard {

    /**
     * 确认当前请求处于平台工作区
     *
     * @throws BizException 当前不是平台工作区时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public static void assertPlatform() {
        if (!UserContextHolder.session().isPlatform()) {
            log.warn("工作区断言拒绝 userId:{} tenantId:{} contextType:{} reason:platform-required",
                UserContextHolder.userId(), UserContextHolder.tenantId(), UserContextHolder.workspaceType());
            throw BizException.i18n(ResultCode.API_PERMISSION_DENIED, "common.workspace.platform-required");
        }
    }

    /**
     * 确认当前请求处于租户工作区，并返回当前租户 ID
     *
     * @return {@link Long} 当前租户 ID
     * @throws BizException 当前上下文不是租户工作区时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public static Long assertTenant() {
        if (!UserContextHolder.session().isTenant()) {
            log.warn("工作区断言拒绝 userId:{} tenantId:{} contextType:{} reason:tenant-required",
                UserContextHolder.userId(), UserContextHolder.tenantId(), UserContextHolder.workspaceType());
            throw BizException.i18n(ResultCode.API_PERMISSION_DENIED, "common.workspace.tenant-required");
        }
        return UserContextHolder.tenantId();
    }

    /**
     * 确认当前请求匹配指定工作区
     *
     * @param expected 期望的工作区类型
     * @throws BizException             当前工作区不匹配时抛出
     * @throws IllegalArgumentException 未指定具体工作区或传入 ALL 时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public static void assertMatches(WorkspaceType expected) {
        if (expected == WorkspaceType.PLATFORM) {
            assertPlatform();
            return;
        }
        if (expected == WorkspaceType.TENANT) {
            assertTenant();
            return;
        }
        throw new IllegalArgumentException("工作区断言必须指定平台或租户");
    }

    /**
     * 读取当前请求工作区类型
     *
     * @return {@link WorkspaceType} 当前工作区；未设置时按平台处理
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public static WorkspaceType current() {
        return UserContextHolder.workspaceType();
    }
}
