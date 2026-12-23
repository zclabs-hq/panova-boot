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

package cn.zclabs.panova.modules.system.infrastructure.monitor;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.time.Duration;

/**
 * 系统监控模块的 Redis 键与保留时长常量，集中维护 {@code panova:monitor:*} 命名空间
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class MonitorRedisKeys {

    /**
     * 通知各实例采集快照的频道，消息内容是发起实例的标识
     */
    public static final String CAPTURE_TOPIC = "panova:monitor:capture";

    /**
     * 记录在线实例标识的 Set
     */
    public static final String INSTANCES_KEY = "panova:monitor:instances";

    /**
     * 记录近期活跃实例及其最后心跳毫秒时间戳的 Hash，用于识别刚失联掉线的实例
     */
    public static final String KNOWN_INSTANCES_KEY = "panova:monitor:known-instances";

    /**
     * 单个实例快照的键前缀，后接实例标识
     */
    public static final String SNAPSHOT_KEY_PREFIX = "panova:monitor:snapshot:";

    /**
     * 单个实例 24 小时历史趋势 ZSET 键前缀，后接实例标识，score 为采集毫秒时间戳
     */
    public static final String HISTORY_KEY_PREFIX = "panova:monitor:history:";

    /**
     * 单个实例告警状态机 Hash 键前缀，后接实例标识
     */
    public static final String ALERT_STATE_KEY_PREFIX = "panova:monitor:alert-state:";

    /**
     * 监控告警巡检分布式锁名称（经 {@code @DistributedLock} 加上 {@code panova:lock:} 前缀）
     */
    public static final String ALERT_CHECK_LOCK = "monitor-alert-check";

    /**
     * 快照有效期，长于页面最大轮询间隔与后台 60 秒采样间隔，避免两轮之间短暂过期
     */
    public static final Duration SNAPSHOT_TTL = Duration.ofSeconds(90);

    /**
     * 趋势点在 Redis ZSET 中的保留时长
     */
    public static final Duration HISTORY_RETENTION = Duration.ofHours(24);

    /**
     * 趋势 ZSET 键的过期时间，略长于 24 小时保留窗口，实例下线后到期自动删除
     */
    public static final Duration HISTORY_TTL = Duration.ofHours(25);

    /**
     * 已知活跃实例集合的保留时长，容器下线超过该时长后到期删除
     */
    public static final Duration KNOWN_INSTANCES_TTL = Duration.ofHours(24);

    /**
     * 告警状态 Hash 的保留时长，长于冷却期和失联检测窗口
     */
    public static final Duration ALERT_STATE_TTL = Duration.ofHours(48);

    /**
     * 拼接实例快照键
     *
     * @param instanceId 实例标识
     * @return {@link String} 快照键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static String snapshotKey(String instanceId) {
        return SNAPSHOT_KEY_PREFIX + instanceId;
    }

    /**
     * 拼接实例趋势历史键
     *
     * @param instanceId 实例标识
     * @return {@link String} 趋势历史键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static String historyKey(String instanceId) {
        return HISTORY_KEY_PREFIX + instanceId;
    }

    /**
     * 拼接实例告警状态键
     *
     * @param instanceId 实例标识
     * @return {@link String} 告警状态键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static String alertStateKey(String instanceId) {
        return ALERT_STATE_KEY_PREFIX + instanceId;
    }
}
