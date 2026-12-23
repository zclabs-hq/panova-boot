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

package cn.zclabs.panova.infrastructure.job;

import cn.zclabs.panova.infrastructure.job.protocol.JobCallbackItemPayload;

import java.util.Collection;
import java.util.List;

/**
 * 任务执行结果失败回调的持久化补偿存储接口
 * <p>
 * 保证发送失败的执行结果落盘留存、支持进程重启后恢复补发，并在调度中心确认接收后清理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
public interface PanovaJobCallbackStore {

    /**
     * 持久化保存待补偿回调；达到容量上限时拒绝写入并保留已有记录，不静默淘汰历史数据
     *
     * @param item 待补偿的执行结果回调
     * @return {@code boolean} 写入或更新成功返回 true，达到上限或参数无效返回 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    boolean save(JobCallbackItemPayload item);

    /**
     * 按时间先后读取最多 {@code maxCount} 条待补偿回调，读取不移除持久化记录
     *
     * @param maxCount 单批最大读取条数
     * @return {@link List} 待重发的回调条目列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    List<JobCallbackItemPayload> peekBatch(int maxCount);

    /**
     * 在调度中心确认接收后删除对应的持久化回调记录
     *
     * @param items 已确认发送成功的回调条目
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    void acknowledge(Collection<JobCallbackItemPayload> items);

    /**
     * 返回当前待补偿的回调条目总数
     *
     * @return {@code int} 持久化待补偿条数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    int pendingCount();

    /**
     * 留存调度端明确无法匹配的执行结果，成功后才允许从待发队列清除
     *
     * @param item 已删除或分组不符的执行记录回调
     * @return {@code boolean} 已完成隔离时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    default boolean quarantine(JobCallbackItemPayload item) {
        return false;
    }

    /**
     * 返回因达到容量上限或持久化异常被拒绝的累计回调条数
     *
     * @return {@code long} 累计被拒绝条数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    long rejectedCount();

    /**
     * 判断当前持久化存储是否已达到容量上限（包含已预留与已落盘记录）
     *
     * @return {@code boolean} 达到上限时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    default boolean isCapacityReached() {
        return false;
    }

    /**
     * 原子检查并在受理任务前预留一份回调容量，覆盖接收到远端确认的完整生命周期
     *
     * @param logId 执行记录 ID
     * @return {@link ReservationResult} 预留结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    default ReservationResult reserve(long logId) {
        return isCapacityReached() ? ReservationResult.CAPACITY_FULL : ReservationResult.RESERVED;
    }

    /**
     * 释放在接入校验、阻塞拒绝或同步派发拒绝阶段未能进入执行队列的容量预留，不影响已落盘回调
     *
     * @param logId 执行记录 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    default void releaseReservation(long logId) {
        // 默认无状态预留
    }

    /**
     * 返回当前已预留但尚未完成落盘的回调占位数量
     *
     * @return {@code int} 预留占位数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    default int reservedCount() {
        return 0;
    }

    /**
     * 回调容量预留结果
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    enum ReservationResult {
        /**
         * 预留成功
         */
        RESERVED,

        /**
         * 存在同 logId 的未确认或已预留记录
         */
        DUPLICATE,

        /**
         * 已占用容量（已预留 + 已落盘）达到上限
         */
        CAPACITY_FULL
    }
}
