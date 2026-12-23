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

package cn.zclabs.panova.infrastructure.cache;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;

import java.util.List;

/**
 * 集中声明由 {@link RedisClient} 执行的 Redis Lua 脚本
 * 通用脚本包内可见，业务脚本经 {@link RedisClient#executeScript} 调用；各脚本注明 KEYS、ARGV 和返回值
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-24
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RedisScripts {

    // ==================== 通用操作 ====================

    /**
     * 同一次脚本调用写入一个或多个 Hash 字段并续期整个键
     * KEYS 为 Hash 键；ARGV 第一个为有效毫秒，其后依次为字段和值
     */
    static final RedisScript<Long> HASH_PUT_AND_EXPIRE = new DefaultRedisScript<>(
        "redis.call('HSET', KEYS[1], unpack(ARGV, 2)); return redis.call('PEXPIRE', KEYS[1], ARGV[1])",
        Long.class);

    /**
     * 两个字段仍存在时才续期整个 Hash；缓存被删除后不能重新创建
     * KEYS 为 Hash 键；ARGV 依次为两个字段、有效毫秒
     */
    static final RedisScript<Long> HASH_EXPIRE_IF_FIELDS_EXIST = new DefaultRedisScript<>(
        "if redis.call('HEXISTS', KEYS[1], ARGV[1]) == 0 or redis.call('HEXISTS', KEYS[1], ARGV[2]) == 0 "
            + "then return 0 end; return redis.call('PEXPIRE', KEYS[1], ARGV[3])",
        Long.class);

    /**
     * 当前两个字段与期望原值一致时，原子写入两个新值并续期整个 Hash
     * KEYS 为 Hash 键；ARGV 依次为两个字段、两个字段各自的“原值是否存在”标记和期望原值、两个新值、有效毫秒
     */
    static final RedisScript<Long> HASH_PUT_PAIR_IF_UNCHANGED = new DefaultRedisScript<>(
        "local a = redis.call('HGET', KEYS[1], ARGV[1]); local b = redis.call('HGET', KEYS[1], ARGV[2]); "
            + "if (ARGV[3] == '0' and a) or (ARGV[3] == '1' and a ~= ARGV[4]) "
            + "or (ARGV[5] == '0' and b) or (ARGV[5] == '1' and b ~= ARGV[6]) then return 0 end; "
            + "redis.call('HSET', KEYS[1], ARGV[1], ARGV[7], ARGV[2], ARGV[8]); "
            + "return redis.call('PEXPIRE', KEYS[1], ARGV[9])",
        Long.class);

    /**
     * 当前值与期望值一致时才删除键，比较和删除在同一脚本内完成
     * KEYS 为键；ARGV 为期望值
     */
    static final RedisScript<Long> DELETE_IF_VALUE_EQUALS = new DefaultRedisScript<>(
        "if redis.call('GET', KEYS[1]) == ARGV[1] then return redis.call('DEL', KEYS[1]) end; return 0",
        Long.class);

    /**
     * 按步长自增；自增后的值等于步长说明计数键是本次新建的，此时设置过期时间
     * KEYS 为计数键；ARGV 依次为步长、窗口毫秒
     */
    static final RedisScript<Long> INCREMENT_IN_WINDOW = new DefaultRedisScript<>(
        "local count = redis.call('INCRBY', KEYS[1], ARGV[1]); "
            + "if count == tonumber(ARGV[1]) then redis.call('PEXPIRE', KEYS[1], ARGV[2]) end; return count",
        Long.class);

    /**
     * 按顺序检查多个计数键，都未达到上限时各加一，新建的计数键按各自窗口设置过期时间；
     * 任一键已达上限时都不加，返回 {该键的序号, 剩余毫秒}，序号从 1 开始；都未达上限时返回 {0, 0}
     * KEYS 为各计数键；ARGV 前一半依次为各键上限，后一半依次为各键窗口毫秒
     */
    @SuppressWarnings("rawtypes")
    static final RedisScript<List> INCREMENT_WITHIN_LIMITS = new DefaultRedisScript<>("""
        local count = #KEYS
        for index, key in ipairs(KEYS) do
            if tonumber(redis.call('get', key) or '0') >= tonumber(ARGV[index]) then
                return {index, redis.call('pttl', key)}
            end
        end
        for index, key in ipairs(KEYS) do
            if redis.call('incr', key) == 1 then
                redis.call('pexpire', key, ARGV[count + index])
            end
        end
        return {0, 0}
        """, List.class);

    /**
     * 原子累计事件次数并续期 Hash，冷却期内返回 {0, 0}，放行时返回 {累计次数, 首次时间毫秒} 并清空累计值
     * Hash 字段 count 为累计次数、first 为首次时间、sent 为上次放行时间
     * KEYS 为 Hash 键；ARGV 依次为本次时间毫秒、冷却毫秒、保留毫秒
     */
    @SuppressWarnings("rawtypes")
    static final RedisScript<List> INCREMENT_WITH_COOLDOWN = new DefaultRedisScript<>("""
        local count = redis.call('hincrby', KEYS[1], 'count', 1)
        redis.call('hsetnx', KEYS[1], 'first', ARGV[1])
        redis.call('pexpire', KEYS[1], ARGV[3])
        local sent = redis.call('hget', KEYS[1], 'sent')
        if sent and tonumber(ARGV[1]) - tonumber(sent) < tonumber(ARGV[2]) then
            return {0, 0}
        end
        local first = tonumber(redis.call('hget', KEYS[1], 'first'))
        redis.call('hset', KEYS[1], 'sent', ARGV[1], 'count', 0)
        redis.call('hdel', KEYS[1], 'first')
        return {count, first}
        """, List.class);

    /**
     * 向有序集合写入单个成员、移除分值不高于截止值的过期成员并续期整个键
     * KEYS 为有序集合键；ARGV 依次为成员分值、成员内容、移除上限分值、有效毫秒
     */
    static final RedisScript<Long> ZSET_ADD_AND_TRIM_BY_SCORE = new DefaultRedisScript<>("""
        redis.call('ZADD', KEYS[1], ARGV[1], ARGV[2])
        redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', ARGV[3])
        return redis.call('PEXPIRE', KEYS[1], ARGV[4])
        """, Long.class);

    // ==================== 登录失败 ====================

    /**
     * {@code LoginLockManager} 使用的失败计数与递增锁定，每达到上限的整数倍触发一次锁定
     * 第 n 轮锁定时长为首次时长的 2 的 n-1 次方，不超过上限；计数保留到锁定结束之后
     * 返回 {距下次锁定的剩余次数, 本轮锁定秒数}，剩余次数为 0 表示本次锁定
     * KEYS 依次为失败计数、锁定标记；ARGV 依次为保留秒数、上限、首次锁定秒数、锁定秒数上限
     */
    @SuppressWarnings("rawtypes")
    public static final RedisScript<List> LOGIN_FAILURE_RECORD = new DefaultRedisScript<>("""
        local count = redis.call('incr', KEYS[1])
        local retention = tonumber(ARGV[1])
        local maxFailures = tonumber(ARGV[2])
        local maxLock = tonumber(ARGV[4])
        local lockSeconds = tonumber(ARGV[3])
        for _ = 2, math.ceil(count / maxFailures) do
            if lockSeconds >= maxLock then
                break
            end
            lockSeconds = lockSeconds * 2
        end
        lockSeconds = math.min(lockSeconds, maxLock)
        local remaining = (maxFailures - count % maxFailures) % maxFailures
        if remaining > 0 then
            redis.call('expire', KEYS[1], retention)
        else
            redis.call('set', KEYS[2], '1', 'EX', lockSeconds)
            redis.call('expire', KEYS[1], lockSeconds + retention)
        end
        return {remaining, lockSeconds}
        """, List.class);

    // ==================== 验证码 ====================

    /**
     * {@code VerifyCodeManager} 使用的验证码核对脚本，Hash 字段 h 为摘要、a 为剩余尝试次数
     * 返回 0 表示不存在，1 表示通过并删除，2 表示失败且可重试，3 表示次数用尽并删除，与 {@code VerifyCodeManager.CheckResult} 对应
     * KEYS 为验证码键；ARGV 为提交的验证码摘要
     */
    public static final RedisScript<Long> VERIFY_CODE_CHECK = new DefaultRedisScript<>("""
        local stored = redis.call('hget', KEYS[1], 'h')
        if not stored then
            return 0
        end
        if stored == ARGV[1] then
            redis.call('del', KEYS[1])
            return 1
        end
        if redis.call('hincrby', KEYS[1], 'a', -1) <= 0 then
            redis.call('del', KEYS[1])
            return 3
        end
        return 2
        """, Long.class);
}
