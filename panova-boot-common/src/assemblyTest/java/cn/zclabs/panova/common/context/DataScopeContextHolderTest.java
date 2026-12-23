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

import cn.zclabs.panova.common.exception.BizException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 数据范围临时切换：关闭数据权限与改用 WRITE 规则后，正常结束、抛出异常和嵌套调用都恢复进入前的上下文
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
class DataScopeContextHolderTest {

    @AfterEach
    void clear() {
        DataScopeContextHolder.clear();
    }

    @Test
    void unscopedRestoresScopedAfterSuccess() {
        DataScopeContext scoped = DataScopeContext.scoped();
        DataScopeContextHolder.set(scoped);
        DataScopeContextHolder.runUnscoped(() -> assertTrue(DataScopeContextHolder.get().isUnscoped()));
        assertSame(scoped, DataScopeContextHolder.get());
    }

    @Test
    void unscopedRestoresScopedAfterException() {
        DataScopeContext scoped = DataScopeContext.scoped();
        DataScopeContextHolder.set(scoped);
        assertThrows(IllegalStateException.class, () -> DataScopeContextHolder.callUnscoped(() -> {
            throw new IllegalStateException("x");
        }));
        assertSame(scoped, DataScopeContextHolder.get());
    }

    @Test
    void nestedUnscopedRestoresOuterUnscoped() {
        DataScopeContextHolder.runUnscoped(() -> {
            DataScopeContext outer = DataScopeContextHolder.get();
            DataScopeContextHolder.runUnscoped(() -> assertTrue(DataScopeContextHolder.get().isUnscoped()));
            assertSame(outer, DataScopeContextHolder.get());
        });
        assertNull(DataScopeContextHolder.get());
    }

    @Test
    void writeRulesRejectMissingContext() {
        assertThrows(BizException.class, () -> DataScopeContextHolder.callWithWriteRules(() -> true));
        assertNull(DataScopeContextHolder.get());
    }

    @Test
    void nestedWriteRulesRestoreReadScopeEvenOnFailure() {
        DataScopeContext original = DataScopeContext.scoped();
        DataScopeContextHolder.set(original);
        assertThrows(IllegalStateException.class, () -> DataScopeContextHolder.callWithWriteRules(() -> {
            assertTrue(DataScopeContextHolder.get().isWriteScoped());
            assertTrue(DataScopeContextHolder.callWithWriteRules(() -> DataScopeContextHolder.get().isWriteScoped()));
            assertTrue(DataScopeContextHolder.get().isWriteScoped());
            throw new IllegalStateException("test failure");
        }));
        assertSame(original, DataScopeContextHolder.get());
    }

    @Test
    void writeRulesKeepExplicitSystemUnscoped() {
        DataScopeContext original = DataScopeContext.unscoped();
        DataScopeContextHolder.set(original);
        assertTrue(DataScopeContextHolder.callWithWriteRules(() -> DataScopeContextHolder.get().isUnscoped()));
        assertSame(original, DataScopeContextHolder.get());
    }
}
