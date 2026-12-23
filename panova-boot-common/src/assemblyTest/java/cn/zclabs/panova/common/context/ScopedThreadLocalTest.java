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

import org.junit.jupiter.api.Test;

import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 验证通用线程本地值的隔离、嵌套恢复和异常清理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
class ScopedThreadLocalTest {

    @Test
    void restoresNestedValuesAfterException() {
        ScopedThreadLocal<String> local = new ScopedThreadLocal<>();
        local.set("original");
        local.runWith("outer", () -> {
            assertThrows(IllegalStateException.class, () -> local.runWith("inner", () -> {
                assertEquals("inner", local.peek());
                throw new IllegalStateException("test");
            }));
            assertEquals("outer", local.peek());
        });
        assertEquals("original", local.peek());
        local.clear();
    }

    @Test
    void restoresAbsenceAndRemovesNullBindings() {
        ScopedThreadLocal<String> local = new ScopedThreadLocal<>();
        assertEquals("temporary", local.callWith("temporary", local::peek));
        assertFalse(local.isPresent());
        assertThrows(IllegalStateException.class, () -> local.runWith("temporary", () -> {
            throw new IllegalStateException("test");
        }));
        assertNull(local.peek());
        local.set("value");
        local.set(null);
        assertFalse(local.isPresent());
    }

    @Test
    void rejectsNullActionsWithoutChangingOriginalValue() {
        ScopedThreadLocal<String> local = new ScopedThreadLocal<>();
        local.set("original");
        assertThrows(NullPointerException.class, () -> local.callWith(null, local::peek));
        assertThrows(NullPointerException.class, () -> local.callWith("temporary", null));
        assertThrows(NullPointerException.class, () -> local.runWith("temporary", null));
        assertEquals("original", local.peek());
        local.clear();
    }

    @Test
    void keepsThreadsAndInstancesIndependent() throws Exception {
        ScopedThreadLocal<String> first = new ScopedThreadLocal<>();
        ScopedThreadLocal<String> second = new ScopedThreadLocal<>();
        first.set("caller");
        assertNull(second.peek());
        try (var executor = Executors.newSingleThreadExecutor()) {
            assertNull(executor.submit(first::peek).get());
            executor.submit(() -> first.runWith("worker", () -> assertEquals("worker", first.peek()))).get();
            assertNull(executor.submit(first::peek).get());
            assertEquals("caller", first.peek());
        } finally {
            first.clear();
        }
    }
}
