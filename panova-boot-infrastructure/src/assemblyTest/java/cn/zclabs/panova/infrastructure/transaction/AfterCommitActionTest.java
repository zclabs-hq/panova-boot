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

package cn.zclabs.panova.infrastructure.transaction;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 提交后动作：无实际事务立即执行；提交后一次；回滚不执行；同实例不重复注册
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-25
 */
class AfterCommitActionTest {

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
        TransactionSynchronizationManager.setActualTransactionActive(false);
        TransactionSynchronizationManager.setCurrentTransactionReadOnly(false);
    }

    @Test
    void runsImmediatelyWithoutTransaction() {
        AtomicInteger count = new AtomicInteger();
        AfterCommitAction.run(count::incrementAndGet);
        assertEquals(1, count.get());
    }

    @Test
    void runsImmediatelyWhenSynchronizationActiveButNoActualTransaction() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(false);
        AtomicInteger count = new AtomicInteger();
        AfterCommitAction.run(count::incrementAndGet);
        assertEquals(1, count.get());
        assertEquals(0, TransactionSynchronizationManager.getSynchronizations().size());
    }

    @Test
    void runsOnceAfterCommit() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        AtomicInteger count = new AtomicInteger();
        Runnable action = count::incrementAndGet;
        AfterCommitAction.run(action);
        assertEquals(0, count.get());
        TransactionSynchronizationManager.getSynchronizations()
            .forEach(sync -> sync.afterCommit());
        assertEquals(1, count.get());
    }

    @Test
    void doesNotRunOnRollback() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        AtomicInteger count = new AtomicInteger();
        AfterCommitAction.run(count::incrementAndGet);
        TransactionSynchronizationManager.getSynchronizations()
            .forEach(sync -> sync.afterCompletion(
                org.springframework.transaction.support.TransactionSynchronization.STATUS_ROLLED_BACK));
        assertEquals(0, count.get());
    }

    @Test
    void rollbackActionRunsOnlyAfterRollback() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        AtomicInteger count = new AtomicInteger();
        AfterCommitAction.onRollback(count::incrementAndGet);
        TransactionSynchronizationManager.getSynchronizations()
            .forEach(sync -> sync.afterCompletion(
                org.springframework.transaction.support.TransactionSynchronization.STATUS_ROLLED_BACK));
        assertEquals(1, count.get());
    }

    @Test
    void rollbackActionDoesNotRunAfterCommit() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        AtomicInteger count = new AtomicInteger();
        AfterCommitAction.onRollback(count::incrementAndGet);
        TransactionSynchronizationManager.getSynchronizations()
            .forEach(sync -> sync.afterCompletion(
                org.springframework.transaction.support.TransactionSynchronization.STATUS_COMMITTED));
        assertEquals(0, count.get());
    }

    @Test
    void rollbackActionIsIgnoredWithoutActualTransaction() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(false);
        AtomicInteger count = new AtomicInteger();
        AfterCommitAction.onRollback(count::incrementAndGet);
        assertEquals(0, count.get());
        assertEquals(0, TransactionSynchronizationManager.getSynchronizations().size());
    }

    @Test
    void stillRegistersWhenCurrentTransactionIsReadOnly() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.setCurrentTransactionReadOnly(true);
        AtomicInteger count = new AtomicInteger();
        AfterCommitAction.run(count::incrementAndGet);
        assertEquals(0, count.get());
        assertEquals(1, TransactionSynchronizationManager.getSynchronizations().size());
        TransactionSynchronizationManager.getSynchronizations().forEach(sync -> sync.afterCommit());
        assertEquals(1, count.get());
    }

    @Test
    void sameActionInstanceIsNotRegisteredTwice() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        AtomicInteger count = new AtomicInteger();
        Runnable action = count::incrementAndGet;
        AfterCommitAction.run(action);
        AfterCommitAction.run(action);
        assertEquals(1, TransactionSynchronizationManager.getSynchronizations().size());
        TransactionSynchronizationManager.getSynchronizations()
            .forEach(sync -> sync.afterCommit());
        assertEquals(1, count.get());
    }

    @Test
    void afterCommitRethrowsRuntimeException() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        AfterCommitAction.run(() -> {
            throw new IllegalStateException("side-effect boom");
        });
        IllegalStateException thrown = assertThrows(IllegalStateException.class, () ->
            TransactionSynchronizationManager.getSynchronizations().forEach(sync -> sync.afterCommit()));
        assertEquals("side-effect boom", thrown.getMessage());
    }

    @Test
    void immediatePathPropagatesWithoutWrapping() {
        IllegalStateException thrown = assertThrows(IllegalStateException.class, () ->
            AfterCommitAction.run(() -> {
                throw new IllegalStateException("immediate boom");
            }));
        assertEquals("immediate boom", thrown.getMessage());
    }
}
