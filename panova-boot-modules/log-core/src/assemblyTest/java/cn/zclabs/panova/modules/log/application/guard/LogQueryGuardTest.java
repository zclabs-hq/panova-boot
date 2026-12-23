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

package cn.zclabs.panova.modules.log.application.guard;

import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.exception.BizException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 日志可见范围按工作区切换
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
class LogQueryGuardTest {

    /**
     * 被测日志可见范围校验器
     */
    private final LogQueryGuard guard = new LogQueryGuard();

    /**
     * 清掉线程上下文，避免污染后续用例
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @AfterEach
    void clear() {
        UserContextHolder.clear();
    }

    /**
     * 平台工作区不加租户条件
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Test
    void currentScopeUsesPlatformWhenNotTenant() {
        UserContextHolder.runInPlatform(() -> {
            LogQueryScope scope = guard.currentScope();
            assertTrue(scope.platformWorkspace());
            assertNull(scope.tenantId());
        });
    }

    /**
     * 租户工作区只看本租户
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Test
    void currentScopeUsesTenantWhenTenantContext() {
        UserContextHolder.runInWorkspace(9L, () -> {
            LogQueryScope scope = guard.currentScope();
            assertFalse(scope.platformWorkspace());
            assertEquals(9L, scope.tenantId());
        });
    }

    /**
     * 租户工作区不能调平台专属接口
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Test
    void assertPlatformRejectsTenantContext() {
        UserContextHolder.runInWorkspace(9L, () -> {
            BizException exception = assertThrows(BizException.class, guard::assertPlatform);
            assertEquals("log.query.platform-only", exception.getMessageKey());
        });
    }

    /**
     * 平台工作区可以通过平台专属校验
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Test
    void assertPlatformAllowsPlatformContext() {
        UserContextHolder.runInPlatform(guard::assertPlatform);
    }
}
