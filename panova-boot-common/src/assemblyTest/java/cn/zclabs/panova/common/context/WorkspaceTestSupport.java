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

package cn.zclabs.panova.common.context;

import java.util.Objects;

/**
 * 通过 {@link UserContextHolder} 为测试绑定用户和工作区，可先设置其中任一项，随后补齐另一项
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
public final class WorkspaceTestSupport {

    private WorkspaceTestSupport() {
    }

    /**
     * 保持当前绑定的用户（未绑定时用系统用户），进入只带工作区的会话
     *
     * @param tenantId 租户 ID；为 {@code null} 时进入平台工作区
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public static void enter(Long tenantId) {
        UserContext current = Objects.requireNonNullElseGet(UserContextHolder.peek(), UserContext::ofSystem);
        UserContextHolder.set(current.withSession(UserContext.Session.workspace(tenantId)));
    }

    /**
     * 绑定测试用户；新用户没有会话时沿用线程已绑定的会话，线程也没有会话时不建立工作区；传入 {@code null} 清理绑定
     *
     * @param user 测试用户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public static void bindUser(UserContext user) {
        UserContext.Session bound = UserContextHolder.peekSession();
        UserContextHolder.set(user == null || user.session() != null || bound == null ? user : user.withSession(bound));
    }
}
