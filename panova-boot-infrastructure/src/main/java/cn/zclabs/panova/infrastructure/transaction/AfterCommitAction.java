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

import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 协调缓存、令牌和会话等操作的提交后回调及回滚补偿，不自动另开事务
 * <ul>
 * <li>登记条件：仅在实际事务与事务同步同时开启时登记（不受只读标记影响）</li>
 * <li>无事务行为：提交后动作立即执行并直接传播异常，回滚补偿不登记，失败清理由调用方处理</li>
 * <li>数据与去重：登记前先完成查询并捕获不可变数据，回调读写库需另开事务；同一 {@code Runnable} 实例在同类回调中按引用去重</li>
 * <li>异常边界：提交后异常记录日志并重抛（不回滚已提交事务），回滚补偿异常仅记录日志</li>
 * </ul>
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-24
 */
@Slf4j
public final class AfterCommitAction {

    private AfterCommitAction() {
    }

    /**
     * 登记提交后动作，无实际事务或未开启同步时在当前调用中立即执行
     *
     * @param action 提交后执行的动作；不可为 {@code null}
     * @throws IllegalArgumentException 动作为空时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    public static void run(Runnable action) {
        if (action == null) {
            throw new IllegalArgumentException("after-commit action must not be null");
        }
        // 必须同时看实际事务，仅开了 synchronization 仍应立即执行，否则 afterCommit 永远不会到
        if (!TransactionSynchronizationManager.isSynchronizationActive()
            || !TransactionSynchronizationManager.isActualTransactionActive()) {
            action.run();
            return;
        }
        boolean registered = TransactionSynchronizationManager.getSynchronizations().stream()
            .anyMatch(existing -> existing instanceof AfterCommitSynchronization(Runnable action1)
                && action1 == action);
        if (registered) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new AfterCommitSynchronization(action));
    }

    /**
     * 登记未提交时的补偿动作，没有实际事务或事务同步时直接返回
     * 事务回滚及结果未知都会触发补偿，同一动作实例只登记一次
     *
     * @param action 事务未提交时执行的补偿动作；不可为 {@code null}
     * @throws IllegalArgumentException 动作为空时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    public static void onRollback(Runnable action) {
        if (action == null) {
            throw new IllegalArgumentException("rollback action must not be null");
        }
        if (!TransactionSynchronizationManager.isSynchronizationActive() || !TransactionSynchronizationManager.isActualTransactionActive()) {
            return;
        }
        boolean registered = TransactionSynchronizationManager.getSynchronizations().stream()
            .anyMatch(existing -> existing instanceof RollbackSynchronization(Runnable action1)
                && action1 == action);
        if (registered) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new RollbackSynchronization(action));
    }

    /**
     * 事务成功提交后执行的回调
     *
     * @param action 事务提交后执行的缓存或会话操作
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    private record AfterCommitSynchronization(Runnable action) implements TransactionSynchronization {

        /**
         * 成功提交后执行动作，运行时异常记录后重新抛出，不撤销已提交的数据
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-24
         */
        @Override
        public void afterCommit() {
            try {
                action.run();
            } catch (RuntimeException ex) {
                log.error("数据库已提交但缓存/会话副作用失败", ex);
                throw ex;
            }
        }
    }

    /**
     * 事务未提交时执行的补偿回调
     *
     * @param action 事务回滚或结果未知时执行的补偿操作
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    private record RollbackSynchronization(Runnable action) implements TransactionSynchronization {

        /**
         * 事务未确认提交时执行补偿，补偿的运行时异常仅记录日志
         *
         * @param status 事务完成状态，COMMITTED 时不补偿
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-24
         */
        @Override
        public void afterCompletion(int status) {
            if (status == STATUS_COMMITTED) {
                return;
            }
            try {
                action.run();
            } catch (RuntimeException ex) {
                log.error("数据库事务未提交且回滚补偿失败", ex);
            }
        }
    }
}
