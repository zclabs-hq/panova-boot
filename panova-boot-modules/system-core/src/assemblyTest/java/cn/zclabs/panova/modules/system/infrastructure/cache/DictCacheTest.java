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

package cn.zclabs.panova.modules.system.infrastructure.cache;

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 字典变更只在提交后清理受影响的工作区
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
class DictCacheTest {

    /** 被测字典缓存 */
    private final DictCache cache = new DictCache();

    @AfterEach
    void clear() {
        TransactionSynchronizationManager.clear();
        WorkspaceTestSupport.enter(null);
        cache.evictAllForDictChange("test");
        UserContextHolder.clear();
    }

    @Test
    void startupWithoutSessionClearsSharedDictionaries() {
        WorkspaceTestSupport.enter(10L);
        cache.getByCode("shared", () -> "before");
        UserContextHolder.clear();
        cache.evictAllForDictChange("shared");
        WorkspaceTestSupport.enter(10L);
        assertEquals("after", cache.getByCode("shared", () -> "after"));
    }

    @Test
    void tenantChangesAreScopedAndUseTheOriginalWorkspaceAfterCommit() {
        WorkspaceTestSupport.enter(10L);
        cache.getByCode("changed", () -> "before");
        cache.getByCode("kept", () -> "kept");
        cache.getAll(() -> "all");
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
        cache.evictChanged(List.of("changed", "changed"));
        assertEquals("before", cache.getByCode("changed", () -> "too early"));
        WorkspaceTestSupport.enter(11L);
        cache.getByCode("changed", () -> "other");
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        TransactionSynchronizationManager.clear();
        assertEquals("other", cache.getByCode("changed", () -> "unexpected"));
        WorkspaceTestSupport.enter(10L);
        assertEquals("after", cache.getByCode("changed", () -> "after"));
        assertEquals("kept", cache.getByCode("kept", () -> "unexpected"));
        assertEquals("updated", cache.getAll(() -> "updated"));
        WorkspaceTestSupport.enter(null);
        cache.evictAllForDictChange("kept");
        WorkspaceTestSupport.enter(10L);
        assertEquals("shared", cache.getByCode("kept", () -> "shared"));
    }
}
