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

package cn.zclabs.panova.infrastructure.persistence.mybatis;

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;

import java.lang.management.ManagementFactory;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * 使用毫秒时间、节点编号和序列号生成雪花 ID，同一实例通过同步方法协调并发调用
 * 位段分配为符号位、41 位时间差、5 位数据中心、5 位工作节点和 12 位序列号
 * 多实例须分配不同节点组合，自动推导使用哈希，不提供节点集中登记或冲突检查
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
public class SnowflakeIdGenerator implements IdentifierGenerator {

    /**
     * 自定义纪元：2024-01-01 00:00:00 UTC，缩短时间位占用跨度
     */
    private static final long EPOCH_MILLIS = Instant.parse("2024-01-01T00:00:00Z").toEpochMilli();

    /**
     * 机器与序列位宽定义
     */
    private static final long WORKER_ID_BITS = 5L;

    /**
     * 数据中心编号占用的位数
     */
    private static final long DATACENTER_ID_BITS = 5L;
    /**
     * 同一毫秒内序列号占用的位数
     */
    private static final long SEQUENCE_BITS = 12L;

    /**
     * 各段取值上限
     */
    private static final long MAX_WORKER_ID = ~(-1L << WORKER_ID_BITS);

    /**
     * 数据中心编号允许的最大值
     */
    private static final long MAX_DATACENTER_ID = ~(-1L << DATACENTER_ID_BITS);
    /**
     * 序列号位掩码，用于限制同一毫秒内的编号范围
     */
    private static final long SEQUENCE_MASK = ~(-1L << SEQUENCE_BITS);

    /**
     * 位移量
     */
    private static final long WORKER_ID_SHIFT = SEQUENCE_BITS;

    /**
     * 数据中心编号在最终 ID 中的左移位数
     */
    private static final long DATACENTER_ID_SHIFT = SEQUENCE_BITS + WORKER_ID_BITS;
    /**
     * 时间差在最终 ID 中的左移位数
     */
    private static final long TIMESTAMP_LEFT_SHIFT = SEQUENCE_BITS + WORKER_ID_BITS + DATACENTER_ID_BITS;

    /**
     * 可等待时钟追上的回拨幅度阈值，单位为毫秒，不是等待时长上限
     */
    private static final long MAX_BACKWARD_MILLIS = 5L;

    /**
     * 节点参数
     */
    private final long workerId;

    /**
     * 当前生成器使用的数据中心编号
     */
    private final long datacenterId;

    /**
     * 序列控制
     */
    private long sequence;

    /**
     * 最近一次生成 ID 的毫秒时间，用于检测时钟回退和同毫秒递增
     */
    private long lastTimestamp = -1L;

    /**
     * 创建雪花 ID 生成器，自动解析或使用配置的 workerId / datacenterId
     *
     * @param workerId     工作节点 ID，为 null 时自动推导
     * @param datacenterId 数据中心 ID，为 null 时自动推导
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public SnowflakeIdGenerator(Long workerId, Long datacenterId) {
        this.workerId = pickNodeId(workerId, deriveWorkerId(), MAX_WORKER_ID, "workerId");
        this.datacenterId = pickNodeId(datacenterId, deriveDatacenterId(), MAX_DATACENTER_ID, "datacenterId");
    }

    /**
     * 优先采用显式节点编号，并校验雪花位宽允许的范围
     *
     * @param configuredValue 配置编号，为空时采用推导值
     * @param derivedValue    当前节点推导出的编号
     * @param maxValue        允许的最大编号
     * @param fieldName       异常提示中的配置字段名
     * @return {@code long} 校验后的节点编号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    private static long pickNodeId(Long configuredValue, long derivedValue, long maxValue, String fieldName) {
        long actualValue = Objects.requireNonNullElse(configuredValue, derivedValue);
        if (actualValue < 0 || actualValue > maxValue) {
            throw new IllegalArgumentException("%s 超出范围: %d".formatted(fieldName, actualValue));
        }
        return actualValue;
    }

    /**
     * 根据当前进程标识推导机器 ID
     *
     * @return {@code long} 范围内的机器 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    private static long deriveWorkerId() {
        String runtimeName = ManagementFactory.getRuntimeMXBean().getName();
        return positiveHash(runtimeName) & MAX_WORKER_ID;
    }

    /**
     * 根据主机名推导数据中心 ID，无法读取主机名时使用固定种子
     *
     * @return {@code long} 范围内的数据中心 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    private static long deriveDatacenterId() {
        try {
            String hostName = InetAddress.getLocalHost().getHostName();
            return positiveHash(hostName) & MAX_DATACENTER_ID;
        } catch (UnknownHostException ex) {
            return positiveHash("panova-boot") & MAX_DATACENTER_ID;
        }
    }

    /**
     * 计算非负哈希值，供节点 ID 推导使用
     *
     * @param value 待计算的字符串
     * @return {@code long} 无符号哈希值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    private static long positiveHash(String value) {
        return Integer.toUnsignedLong(Optional.ofNullable(value).map(Object::hashCode).orElse(0));
    }

    /**
     * 读取生成雪花时间段使用的系统毫秒时钟
     *
     * @return {@code long} 当前 Unix 毫秒时间戳
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    private static long currentTimeMillis() {
        return System.currentTimeMillis();
    }

    /**
     * 持续读取系统时钟直到超过指定时间戳，不设置等待超时或主动休眠
     *
     * @param targetTimestamp 目标时间戳
     * @return {@code long} 当前时间戳
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    private static long waitUntil(long targetTimestamp) {
        long timestamp = currentTimeMillis();
        while (timestamp <= targetTimestamp) {
            timestamp = currentTimeMillis();
        }
        return timestamp;
    }

    /**
     * 同步生成下一个雪花 ID，回拨幅度超限时拒绝，小幅回拨或序列耗尽时等待时钟前进
     *
     * @param entity 持久化实体，本实现不读取其字段
     * @return {@link Number} 生成的 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    @Override
    public synchronized Number nextId(Object entity) {
        long timestamp = currentTimeMillis();

        // 1. 先检查机器时间有没有回拨
        if (timestamp < lastTimestamp) {
            long offset = lastTimestamp - timestamp;
            if (offset > MAX_BACKWARD_MILLIS) {
                throw new IllegalStateException("时钟回拨超过允许范围，拒绝生成雪花 ID，offset=%dms".formatted(offset));
            }
            timestamp = waitUntil(lastTimestamp);
        }

        // 2. 同一毫秒就走序列号自增，不同毫秒就从 0 开始
        if (timestamp == lastTimestamp) {
            sequence = (sequence + 1) & SEQUENCE_MASK;
            if (sequence == 0L) {
                timestamp = waitUntil(lastTimestamp);
            }
        } else {
            sequence = 0L;
        }

        // 3. 把时间戳、机房、机器、序列号拼成最终 id
        lastTimestamp = timestamp;
        return ((timestamp - EPOCH_MILLIS) << TIMESTAMP_LEFT_SHIFT) | (datacenterId << DATACENTER_ID_SHIFT)
            | (workerId << WORKER_ID_SHIFT) | sequence;
    }

    /**
     * 返回雪花 ID 的数字字符串，接口名为 nextUUID，但本实现不生成 UUID 格式
     *
     * @param entity 持久化实体
     * @return {@link String} 字符串 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    @Override
    public String nextUUID(Object entity) {
        return Objects.toString(nextId(entity));
    }
}
