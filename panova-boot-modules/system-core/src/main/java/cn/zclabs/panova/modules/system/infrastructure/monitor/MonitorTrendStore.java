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

import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.modules.system.controller.vo.monitor.SysMonitorInstanceVO;
import cn.zclabs.panova.modules.system.domain.model.MonitorTrendPoint;
import com.google.common.primitives.Longs;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 系统监控快照、已知实例心跳与 24 小时趋势点的 Redis 读写封装
 * 经 {@link RedisClient} 访问 Redis，键名和裁剪细节不暴露给业务层
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Component
@RequiredArgsConstructor
public class MonitorTrendStore {

    private final RedisClient redisClient;

    /**
     * 写入实例快照并更新在线实例集合和近期活跃实例心跳时间
     * 先写快照再登记集合，避免读取方看到在线标识却读不到快照
     *
     * @param snapshot 实例快照
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public void storeSnapshot(SysMonitorInstanceVO snapshot) {
        String instanceId = snapshot.instanceId();
        redisClient.setObject(MonitorRedisKeys.snapshotKey(instanceId), snapshot, MonitorRedisKeys.SNAPSHOT_TTL);
        redisClient.setAdd(MonitorRedisKeys.INSTANCES_KEY, instanceId);
        redisClient.expire(MonitorRedisKeys.INSTANCES_KEY, MonitorRedisKeys.SNAPSHOT_TTL);

        Instant heartbeatAt = Objects.requireNonNullElseGet(snapshot.capturedAt(), Instant::now);
        redisClient.hashPutAllAndExpire(MonitorRedisKeys.KNOWN_INSTANCES_KEY,
            Map.of(instanceId, Long.toString(heartbeatAt.toEpochMilli())), MonitorRedisKeys.KNOWN_INSTANCES_TTL);
    }

    /**
     * 读取全部在线实例快照，同时清理快照已过期的实例标识
     *
     * @return {@link List} 按实例标识升序排列的在线实例快照
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public List<SysMonitorInstanceVO> findOnlineSnapshots() {
        Set<String> instanceIds = redisClient.setMembers(MonitorRedisKeys.INSTANCES_KEY);
        if (ObjectUtils.isEmpty(instanceIds)) {
            return List.of();
        }
        Map<String, String> keyByInstanceId = instanceIds.stream()
            .collect(Collectors.toMap(Function.identity(), MonitorRedisKeys::snapshotKey));
        Map<String, SysMonitorInstanceVO> snapshots =
            redisClient.getObjects(keyByInstanceId.values(), SysMonitorInstanceVO.class);

        Object[] offlineIds = instanceIds.stream()
            .filter(instanceId -> !snapshots.containsKey(keyByInstanceId.get(instanceId)))
            .toArray();
        if (offlineIds.length > 0) {
            redisClient.setRemove(MonitorRedisKeys.INSTANCES_KEY, offlineIds);
        }

        return snapshots.values().stream()
            .sorted(Comparator.comparing(SysMonitorInstanceVO::instanceId))
            .toList();
    }

    /**
     * 写入单个趋势采样点到 Redis ZSET，自动裁剪超过 24 小时的旧数据并续期 25 小时
     *
     * @param instanceId 实例标识
     * @param point      趋势采样点
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public void recordTrendPoint(String instanceId, MonitorTrendPoint point) {
        long cutoffEpochMillis = point.capturedAt() - MonitorRedisKeys.HISTORY_RETENTION.toMillis();
        redisClient.zsetAddObjectAndTrim(MonitorRedisKeys.historyKey(instanceId), point, point.capturedAt(),
            cutoffEpochMillis, MonitorRedisKeys.HISTORY_TTL);
    }

    /**
     * 读取指定实例在时间区间内的历史趋势点
     *
     * @param instanceId 实例标识
     * @param from       起始时刻（含）
     * @param to         结束时刻（含）
     * @return {@link List} 按采样时间升序排列的趋势点列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public List<MonitorTrendPoint> findTrendPoints(String instanceId, Instant from, Instant to) {
        return redisClient.zsetRangeObjectsByScore(MonitorRedisKeys.historyKey(instanceId), from.toEpochMilli(),
            to.toEpochMilli(), MonitorTrendPoint.class);
    }

    /**
     * 读取指定实例最新的一条趋势采样点
     *
     * @param instanceId 实例标识
     * @param since      最早查询时刻
     * @param now        当前时刻
     * @return {@link Optional} 最新一条趋势点，区间内无数据时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public Optional<MonitorTrendPoint> findLatestTrendPoint(String instanceId, Instant since, Instant now) {
        if (since == null || now == null || now.isBefore(since)) {
            return Optional.empty();
        }
        return redisClient.zsetLatestObjectByScore(MonitorRedisKeys.historyKey(instanceId), since.toEpochMilli(),
            now.toEpochMilli(), MonitorTrendPoint.class);
    }

    /**
     * 读取近期活跃实例及其最后心跳时间，同时清理格式非法或超过保留窗口的陈旧条目
     *
     * @return {@link Map} 实例标识到最后心跳时间的映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public Map<String, Instant> findKnownInstances() {
        return findKnownInstances(Instant.now());
    }

    /**
     * 按指定当前时刻读取近期活跃实例并清理过期或无效的已知实例字段
     *
     * @param now 当前时刻
     * @return {@link Map} 实例标识到最后心跳时间的映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    Map<String, Instant> findKnownInstances(Instant now) {
        Map<Object, Object> entries = redisClient.hashGetAll(MonitorRedisKeys.KNOWN_INSTANCES_KEY);
        if (ObjectUtils.isEmpty(entries)) {
            return Map.of();
        }
        long cutoffMillis = now.minus(MonitorRedisKeys.KNOWN_INSTANCES_TTL).toEpochMilli();
        List<Object> staleFields = new ArrayList<>();
        Map<String, Instant> known = new LinkedHashMap<>();
        entries.forEach((rawKey, rawValue) -> {
            if (rawKey == null || rawValue == null) {
                if (rawKey != null) {
                    staleFields.add(rawKey);
                }
                return;
            }
            Long millis = Longs.tryParse(rawValue.toString());
            if (millis == null || millis < cutoffMillis) {
                staleFields.add(rawKey);
                return;
            }
            known.put(rawKey.toString(), Instant.ofEpochMilli(millis));
        });
        if (!staleFields.isEmpty()) {
            redisClient.hashDelete(MonitorRedisKeys.KNOWN_INSTANCES_KEY, staleFields.toArray());
        }
        return known;
    }

    /**
     * 从已知活跃实例集合中移除指定实例
     *
     * @param instanceId 实例标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public void removeKnownInstance(String instanceId) {
        redisClient.hashDelete(MonitorRedisKeys.KNOWN_INSTANCES_KEY, instanceId);
    }
}
