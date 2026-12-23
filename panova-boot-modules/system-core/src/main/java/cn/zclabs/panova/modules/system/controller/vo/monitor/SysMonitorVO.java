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

package cn.zclabs.panova.modules.system.controller.vo.monitor;

import cn.zclabs.panova.modules.system.api.enums.MonitorDependencyStatus;
import lombok.Builder;

import java.util.List;

/**
 * 系统监控概览，一次返回全部在线实例、共用 Redis 和各依赖服务的健康状态
 *
 * @param currentInstanceId 处理本次请求的实例标识
 * @param redis             Redis 服务状态
 * @param instances         在线实例快照，按实例标识排序
 * @param dependencies      全系统依赖组件与队列积压健康总览
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-23
 */
@Builder
public record SysMonitorVO(String currentInstanceId, Redis redis, List<SysMonitorInstanceVO> instances,
                           Dependencies dependencies) {

    /**
     * Redis 服务状态
     *
     * @param version          服务版本
     * @param usedMemoryBytes  已用内存字节数
     * @param connectedClients 客户端连接数
     * @param keyCount         当前库的键数量
     * @param hitRate          键命中率，0 到 1，尚无读取时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-23
     */
    @Builder
    public record Redis(String version, Double usedMemoryBytes, Double connectedClients, Double keyCount,
                        Double hitRate) {
    }

    /**
     * 全系统依赖服务与后台队列健康总览
     *
     * @param postgres      PostgreSQL 数据库活跃连接与长事务统计
     * @param taskQueue     后台异步任务队列汇总
     * @param messageQueue  消息投递队列积压汇总
     * @param jobServer     独立调度中心健康状态（未装配 job-bridge 时状态为 DISABLED）
     * @param pdfConversion PDF 转换服务（Gotenberg）健康状态
     * @param extraServices 其他通过 SPI 上报的可选依赖服务列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Builder
    public record Dependencies(Postgres postgres, TaskQueue taskQueue, MessageQueue messageQueue,
                               ExternalService jobServer, ExternalService pdfConversion,
                               List<ExternalService> extraServices) {
    }

    /**
     * PostgreSQL 运行状态
     *
     * @param status             健康状态，只会是 UP、DOWN 或 UNKNOWN
     * @param activeConnections  当前数据库活跃连接数
     * @param longRunningQueries 运行超过 30 秒的长事务查询数
     * @param blockedLocks       等待锁阻塞的会话数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Builder
    public record Postgres(MonitorDependencyStatus status, Long activeConnections, Long longRunningQueries,
                           Long blockedLocks) {
    }

    /**
     * 后台异步任务队列状态（{@code sys_task}）
     *
     * @param pendingCount  排队中任务数
     * @param runningCount  执行中任务数
     * @param failedLast24h 近 24 小时失败任务数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Builder
    public record TaskQueue(long pendingCount, long runningCount, long failedLast24h) {
    }

    /**
     * 消息投递队列状态（{@code sys_message_delivery}）
     *
     * @param pendingCount  待发送及发送中积压数
     * @param failedLast24h 近 24 小时投递失败数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Builder
    public record MessageQueue(long pendingCount, long failedLast24h) {
    }

    /**
     * 可选外部依赖服务健康状态
     *
     * @param code           依赖服务编码，如 {@code job-server}、{@code pdf-conversion}
     * @param status         健康状态
     * @param failedCount24h 近 24 小时失败数，无此指标时为空
     * @param detail         简要探测耗时或说明，可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Builder
    public record ExternalService(String code, MonitorDependencyStatus status, Long failedCount24h, String detail) {
    }
}
