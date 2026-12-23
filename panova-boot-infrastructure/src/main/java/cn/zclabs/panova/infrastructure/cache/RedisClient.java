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

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.util.JsonUtils;
import com.google.common.collect.Lists;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * 封装常用 Redis 操作，对象和列表使用 JsonUtils 编解码，原子操作由 {@link RedisScripts} 提供
 * Redis 异常向上传播；JSON 写入在值为空或序列化失败时跳过
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-25
 */
@Component
@RequiredArgsConstructor
@SuppressWarnings("unused")
public class RedisClient {

    /**
     * SCAN 每轮建议扫描的条数，不保证实际返回条数
     */
    private static final long SCAN_HINT_COUNT = 100L;

    /**
     * 批量删除和读取时单批提交的最大键数，避免把全部匹配键积在内存中，也避免单条命令太大
     */
    private static final int KEY_BATCH_SIZE = 500;

    private final StringRedisTemplate redisTemplate;

    // ==================== String 操作 ====================

    /**
     * 设置字符串值（不过期）
     *
     * @param key   键
     * @param value 值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public void set(String key, String value) {
        redisTemplate.opsForValue().set(key, value);
    }

    /**
     * 设置字符串值（指定过期时间）
     *
     * @param key     键
     * @param value   值
     * @param timeout 过期时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public void set(String key, String value, Duration timeout) {
        redisTemplate.opsForValue().set(key, value, timeout);
    }

    /**
     * 获取字符串值
     *
     * @param key 键
     * @return {@link String} 值；不存在返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public String get(String key) {
        return redisTemplate.opsForValue().get(key);
    }

    /**
     * 一次读取两个版本计数器，任一计数器变化都会使组合版本失效
     *
     * @param globalKey 全局版本键
     * @param scopeKey  工作区版本键
     * @return {@link String} 全局版本和工作区版本，用冒号分隔，缺失的计数器按 0 处理
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-12
     */
    public String getVersionPair(String globalKey, String scopeKey) {
        List<@Nullable String> versions = redisTemplate.opsForValue().multiGet(List.of(globalKey, scopeKey));
        return Objects.requireNonNullElse(versions.getFirst(), Chars.ZERO) + Chars.COLON
            + Objects.requireNonNullElse(versions.getLast(), Chars.ZERO);
    }

    /**
     * 获取计数器的值
     *
     * @param key 键
     * @return {@link Long} 计数值；不存在返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public Long getLong(String key) {
        String value = get(key);
        return value == null ? null : Long.valueOf(value);
    }

    /**
     * 原子读取并删除字符串值（Redis {@code GETDEL}），并发时仅一个调用方能取得值
     *
     * @param key 键
     * @return {@link String} 键存在时返回其值并删除该键；不存在返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public String getAndDelete(String key) {
        return redisTemplate.opsForValue().getAndDelete(key);
    }

    /**
     * 设置值（仅当 key 不存在时），常用于分布式锁
     *
     * @param key     键
     * @param value   值
     * @param timeout 过期时间
     * @return {@link Boolean} 设置成功返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public Boolean setIfAbsent(String key, String value, Duration timeout) {
        return redisTemplate.opsForValue().setIfAbsent(key, value, timeout);
    }

    /**
     * 序列化非空对象后写入并设置有效期，空对象或序列化失败时保留原缓存
     *
     * @param key     键
     * @param value   对象
     * @param timeout 过期时间
     * @param <T>     对象泛型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public <T> void setObject(String key, T value, Duration timeout) {
        writeJson(value, json -> set(key, json, timeout));
    }

    /**
     * 获取对象（JSON 反序列化）
     *
     * @param key   键
     * @param clazz 目标类型
     * @param <T>   对象泛型
     * @return {@code T} 反序列化后的对象；不存在或反序列化失败返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public <T> T getObject(String key, Class<T> clazz) {
        String json = get(key);
        return StringUtils.isEmpty(json) ? null : JsonUtils.fromJson(json, clazz);
    }

    /**
     * 分批用 MGET 读取多个对象（JSON 反序列化），不逐个键往返
     *
     * @param keys  键集合
     * @param clazz 目标类型
     * @param <T>   对象泛型
     * @return {@link Map} 键到对象；不存在或反序列化失败的键不在结果中
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public <T> Map<String, T> getObjects(Collection<String> keys, Class<T> clazz) {
        Map<String, T> result = new HashMap<>();
        for (List<String> batch : partition(keys)) {
            List<@Nullable String> values = redisTemplate.opsForValue().multiGet(batch);
            for (int index = 0; index < values.size(); index++) {
                String json = values.get(index);
                T value = StringUtils.isEmpty(json) ? null : JsonUtils.fromJson(json, clazz);
                if (value != null) {
                    result.put(batch.get(index), value);
                }
            }
        }
        return result;
    }

    /**
     * 按单批上限切分键，批量读写共用
     *
     * @param keys 键集合，不含空键
     * @return {@link List} 每批不超过 {@link #KEY_BATCH_SIZE} 个键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    private static List<List<String>> partition(Collection<String> keys) {
        return Lists.partition(List.copyOf(keys), KEY_BATCH_SIZE);
    }

    /**
     * 序列化列表后写入并设置有效期，空列表可写入，空引用或序列化失败时跳过
     *
     * @param key     键
     * @param list    对象列表
     * @param timeout 过期时间
     * @param <T>     元素泛型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    private <T> void setList(String key, List<T> list, Duration timeout) {
        writeJson(list, json -> set(key, json, timeout));
    }

    /**
     * 获取对象列表（JSON 反序列化）
     *
     * @param key         键
     * @param elementType 列表元素类型
     * @param <T>         元素泛型
     * @return {@link List} JSON 工具解析的列表，键无内容或解析失败时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public <T> List<T> getList(String key, Class<T> elementType) {
        String json = get(key);
        return StringUtils.isEmpty(json) ? List.of() : JsonUtils.fromJsonList(json, elementType);
    }

    /**
     * 单次读取缓存内容，区分键无内容和已存储的列表，包括有效的空列表
     * 本方法不严格校验缓存 JSON，解析失败也可能得到存在的空列表，不能据此证明数据有效
     *
     * @param key         键
     * @param elementType 列表元素类型
     * @param <T>         元素泛型
     * @return {@link Optional} 反序列化后的列表；键缺失时返回 {@link Optional#empty()}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    private <T> Optional<List<T>> getListOptional(String key, Class<T> elementType) {
        String json = get(key);
        if (StringUtils.isEmpty(json)) {
            return Optional.empty();
        }
        return Optional.of(JsonUtils.fromJsonList(json, elementType));
    }

    /**
     * 读取列表缓存，未命中时加载并写入，空列表视为命中，命中后不续期
     * 并发未命中可能重复加载，加载与 Redis 异常向上传播
     *
     * @param key         键
     * @param elementType 列表元素类型
     * @param timeout     写入时的过期时间
     * @param loader      缓存未命中时的加载函数，结果须非 null 且不含 null 元素
     * @param <T>         元素泛型
     * @return {@link List} 不可修改的缓存值或加载后的值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public <T> List<T> getListOrLoad(String key, Class<T> elementType, Duration timeout, Supplier<List<T>> loader) {
        return getListOptional(key, elementType).map(List::copyOf).orElseGet(() -> {
            List<T> loaded = List.copyOf(loader.get());
            setList(key, loaded, timeout);
            return loaded;
        });
    }

    // ==================== Key 操作 ====================

    /**
     * 删除单个键
     *
     * @param key 键
     * @return {@link Boolean} 删除成功返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public Boolean delete(String key) {
        return redisTemplate.delete(key);
    }

    /**
     * 批量删除键
     *
     * @param keys 键集合
     * @return {@link Long} 成功删除的数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public Long delete(Collection<String> keys) {
        return redisTemplate.delete(keys);
    }

    /**
     * 分批删除大量键，每批一条 DEL，单条命令不会因键太多长时间占住 Redis
     *
     * @param keys 键集合
     * @return {@code long} 实际删除的键数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public long deleteInBatches(Collection<String> keys) {
        return partition(keys).stream()
            .mapToLong(batch -> Objects.requireNonNullElse(redisTemplate.delete(batch), 0L))
            .sum();
    }

    /**
     * 当前值与期望值一致时删除键，用于按持有者标识释放锁等场景，避免删掉已被其他请求重新写入的值
     *
     * @param key           键
     * @param expectedValue 期望的当前值
     * @return {@code boolean} 值一致并删除成功返回 true；键不存在或值已变化返回 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public boolean deleteIfValueEquals(String key, String expectedValue) {
        Long result = redisTemplate.execute(RedisScripts.DELETE_IF_VALUE_EQUALS, List.of(key), expectedValue);
        return Long.valueOf(1L).equals(result);
    }

    /**
     * 按通配符批量删除键，用 SCAN 分批查找避免 KEYS 阻塞 Redis
     * 仅用于低频管理操作，匹配规则须足够具体，以免误删前缀相近的其他键
     *
     * @param pattern Redis 匹配模式（如 {@code panova:some:prefix:*}）
     * @return {@code long} 实际删除的键数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public long deleteByPattern(String pattern) {
        if (StringUtils.isBlank(pattern)) {
            return 0L;
        }

        // 1. 边扫描边删除满批的键，不在内存中保留全部匹配结果
        List<String> keys = new ArrayList<>(KEY_BATCH_SIZE);
        long removed = 0L;
        try (Cursor<String> cursor = redisTemplate.scan(ScanOptions.scanOptions().match(pattern).count(SCAN_HINT_COUNT).build())) {
            while (cursor.hasNext()) {
                keys.add(cursor.next());
                if (keys.size() == KEY_BATCH_SIZE) {
                    removed += Objects.requireNonNullElse(redisTemplate.delete(keys), 0L);
                    keys.clear();
                }
            }
        }

        // 2. 扫描结束后删除不足一批的剩余键，累计实际删除数量
        if (!keys.isEmpty()) {
            removed += Objects.requireNonNullElse(redisTemplate.delete(keys), 0L);
        }

        return removed;
    }

    /**
     * 使用 Redis SCAN 分批扫描匹配的键名，避免 KEYS 一次遍历键空间时阻塞 Redis
     * 结果汇总在内存中，仅供低频管理操作使用，调用方应限制匹配范围
     *
     * @param pattern Redis 匹配模式（如 {@code panova:some:prefix:*}）
     * @return {@link List} 匹配的键列表，匹配模式为空白时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public List<String> scanKeys(String pattern) {
        if (StringUtils.isBlank(pattern)) {
            return List.of();
        }

        List<String> keys = new ArrayList<>();
        try (Cursor<String> cursor = redisTemplate.scan(ScanOptions.scanOptions().match(pattern).count(SCAN_HINT_COUNT).build())) {
            cursor.forEachRemaining(keys::add);
        }
        return keys;
    }

    /**
     * 判断键是否存在
     *
     * @param key 键
     * @return {@link Boolean} 存在返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public Boolean hasKey(String key) {
        return redisTemplate.hasKey(key);
    }

    /**
     * 设置键的过期时间
     *
     * @param key     键
     * @param timeout 过期时间
     * @return {@link Boolean} 设置成功返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public Boolean expire(String key, Duration timeout) {
        return redisTemplate.expire(key, timeout);
    }

    /**
     * 获取键的剩余过期时间，单位为秒
     *
     * @param key 键
     * @return {@link Long} 剩余秒数；-1 表示永不过期，-2 表示键不存在
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public Long getExpireSeconds(String key) {
        return redisTemplate.getExpire(key, TimeUnit.SECONDS);
    }

    // ==================== 计数器 ====================

    /**
     * 自增 1
     *
     * @param key 键
     * @return {@link Long} 自增后的值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public Long increment(String key) {
        return redisTemplate.opsForValue().increment(key);
    }

    /**
     * 自增指定步长
     *
     * @param key   键
     * @param delta 步长
     * @return {@link Long} 自增后的值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public Long increment(String key, long delta) {
        return redisTemplate.opsForValue().increment(key, delta);
    }

    /**
     * 自减 1
     *
     * @param key 键
     * @return {@link Long} 自减后的值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public Long decrement(String key) {
        return redisTemplate.opsForValue().decrement(key);
    }

    /**
     * 按步长自增，本次自增新建了计数键时设置过期时间，用于“从第一次计数开始计时”的窗口计数
     * <p>
     * 自增和设置过期时间在同一个脚本里完成，进程在两步之间退出也不会留下永不过期的计数键
     *
     * @param key    键
     * @param delta  步长，必须大于 0
     * @param window 计数窗口，从新建计数键时开始计时
     * @return {@link Long} 自增后的值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public Long incrementInWindow(String key, long delta, Duration window) {
        return redisTemplate.execute(RedisScripts.INCREMENT_IN_WINDOW, List.of(key), String.valueOf(delta),
            String.valueOf(window.toMillis()));
    }

    /**
     * 原子检查并递增多个限流计数，任一键达到上限时全部不增加，新键按各自窗口设置过期时间
     *
     * @param limits 各计数键的上限和窗口，不能为空，按顺序检查
     * @return {@link WindowLimit.Result} 都未达上限时为 {@link WindowLimit.Result#PASSED}，否则带第一个已达上限的下标和剩余毫秒
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public WindowLimit.Result incrementWithinLimits(List<WindowLimit> limits) {
        if (limits.isEmpty()) {
            throw new IllegalArgumentException("限额计数至少需要一个计数键");
        }
        // 1. 脚本的 ARGV 前一半为各键上限，后一半为各键窗口毫秒，顺序与 KEYS 一致
        List<String> keys = limits.stream().map(WindowLimit::key).toList();
        Object[] args = Stream.concat(limits.stream().map(limit -> String.valueOf(limit.limit())),
            limits.stream().map(limit -> String.valueOf(limit.window().toMillis()))).toArray();
        List<?> result = redisTemplate.execute(RedisScripts.INCREMENT_WITHIN_LIMITS, keys, args);

        // 2. 脚本返回的序号从 1 开始，0 表示都未达上限
        if (result == null || result.size() != 2) {
            throw new IllegalStateException("限额计数脚本返回值异常: %s".formatted(result));
        }
        int position = ((Number) result.get(0)).intValue();
        return position == 0 ? WindowLimit.Result.PASSED
            : new WindowLimit.Result(position - 1, ((Number) result.get(1)).longValue());
    }

    /**
     * 原子累计事件次数，首次或距上次放行满冷却期时返回累计结果
     * 冷却期结束后须再次调用才会放行，无新调用时未返回的计数随键过期
     *
     * @param key       键
     * @param now       本次发生时间，多实例间的时钟偏差只影响冷却边界
     * @param cooldown  两次放行的最小间隔
     * @param retention 最后一次发生后键的保留时长，应不短于冷却时间
     * @return {@link Optional} 本次放行时为累计结果，冷却期内为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public Optional<CooldownBatch> incrementWithCooldown(String key, Instant now, Duration cooldown, Duration retention) {
        List<?> result = redisTemplate.execute(RedisScripts.INCREMENT_WITH_COOLDOWN, List.of(key),
            String.valueOf(now.toEpochMilli()), String.valueOf(cooldown.toMillis()), String.valueOf(retention.toMillis()));
        if (result == null || result.size() != 2) {
            throw new IllegalStateException("冷却计数脚本返回值异常: %s".formatted(result));
        }
        long count = ((Number) result.get(0)).longValue();
        return count == 0 ? Optional.empty()
            : Optional.of(new CooldownBatch(count, Instant.ofEpochMilli(((Number) result.get(1)).longValue())));
    }

    // ==================== Lua 脚本 ====================

    /**
     * 执行 {@link RedisScripts} 中公开的业务脚本，用于本类没有具名方法、需要多个命令原子执行的业务场景
     *
     * @param script {@link RedisScripts} 中声明的脚本
     * @param keys   脚本中的 {@code KEYS}
     * @param args   脚本中的 {@code ARGV}
     * @param <T>    脚本返回值类型
     * @return {@link T} 脚本返回值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public <T> T executeScript(RedisScript<T> script, List<String> keys, String... args) {
        return redisTemplate.execute(script, keys, (Object[]) args);
    }

    // ==================== Hash 操作 ====================

    /**
     * 设置 Hash 字段值，只供本类写入序列化后的 JSON；调用方写入字段用 {@link #hashPutAll} 或带对象序列化的方法
     *
     * @param key     键
     * @param hashKey 字段名
     * @param value   字段值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    private void hashPut(String key, String hashKey, String value) {
        redisTemplate.opsForHash().put(key, hashKey, value);
    }

    /**
     * 批量设置 Hash 字段
     *
     * @param key 键
     * @param map 字段映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public void hashPutAll(String key, Map<String, String> map) {
        redisTemplate.opsForHash().putAll(key, map);
    }

    /**
     * 获取 Hash 字段值
     *
     * @param key     键
     * @param hashKey 字段名
     * @return {@link Object} 字段值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public Object hashGet(String key, String hashKey) {
        return redisTemplate.opsForHash().get(key, hashKey);
    }

    /**
     * 一次读取同一 Hash 的两个字段，缺失位置保留 null，供刷新缓存原子替换时比较原值
     *
     * @param key         Hash 键
     * @param firstField  第一个字段名
     * @param secondField 第二个字段名
     * @return {@link List} 按参数顺序排列的两个原值，缺失字段对应 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public List<Object> hashGetPair(String key, String firstField, String secondField) {
        List<Object> values = redisTemplate.opsForHash().multiGet(key, List.of(firstField, secondField));
        return Objects.requireNonNullElseGet(values, () -> Arrays.asList(null, null));
    }

    /**
     * 获取 Hash 所有字段
     *
     * @param key 键
     * @return {@link Map} {@link Object} 所有字段映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public Map<Object, Object> hashGetAll(String key) {
        return redisTemplate.opsForHash().entries(key);
    }

    /**
     * 删除 Hash 字段
     *
     * @param key      键
     * @param hashKeys 字段名
     * @return {@link Long} 删除数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public Long hashDelete(String key, Object... hashKeys) {
        return redisTemplate.opsForHash().delete(key, hashKeys);
    }

    /**
     * 从多个 Hash 中删除同一组字段，按批用管道发送，不逐个键等待
     *
     * @param keys     键集合
     * @param hashKeys 字段名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public void hashDeleteInBatches(Collection<String> keys, String... hashKeys) {
        // 管道回调收到的是原始连接，不能强转成 StringRedisConnection，键和字段按 StringRedisTemplate 的 UTF-8 编码转成字节
        byte[][] rawHashKeys = Arrays.stream(hashKeys)
            .map(hashKey -> hashKey.getBytes(StandardCharsets.UTF_8))
            .toArray(byte[][]::new);
        for (List<String> batch : partition(keys)) {
            redisTemplate.executePipelined((RedisCallback<Object>) connection -> {
                batch.forEach(key -> connection.hashCommands().hDel(key.getBytes(StandardCharsets.UTF_8), rawHashKeys));
                return null;
            });
        }
    }

    /**
     * 判断 Hash 字段是否存在
     *
     * @param key     键
     * @param hashKey 字段名
     * @return {@link Boolean} 存在返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public Boolean hashHasKey(String key, String hashKey) {
        return redisTemplate.opsForHash().hasKey(key, hashKey);
    }

    /**
     * 将对象序列化为 JSON 写入 Hash 字段，空值处理同 {@link #setObject(String, Object, Duration)}
     * 本方法不设置有效期，整个 Hash 的有效期由 {@link #expire(String, Duration)} 设置
     *
     * @param key     键
     * @param hashKey 字段名
     * @param value   对象
     * @param <T>     对象泛型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public <T> void hashPutObject(String key, String hashKey, T value) {
        writeJson(value, json -> hashPut(key, hashKey, json));
    }

    /**
     * 读取 Hash 字段并反序列化为对象，处理方式与 {@link #getObject(String, Class)} 一致
     *
     * @param key     键
     * @param hashKey 字段名
     * @param clazz   目标类型
     * @param <T>     对象泛型
     * @return {@code T} 反序列化后的对象；字段缺失或反序列化失败返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public <T> T hashGetObject(String key, String hashKey, Class<T> clazz) {
        Object value = hashGet(key, hashKey);
        return ObjectUtils.isEmpty(value) ? null : JsonUtils.fromJson(value.toString(), clazz);
    }

    /**
     * 将列表序列化为 JSON 后写入 Hash 字段，空列表可写入，空引用或序列化失败时跳过
     *
     * @param key     键
     * @param hashKey 字段名
     * @param list    对象列表
     * @param <T>     元素泛型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public <T> void hashPutList(String key, String hashKey, List<T> list) {
        writeJson(list, json -> hashPut(key, hashKey, json));
    }

    /**
     * 用一次脚本调用写入 Hash 字段并续期整个键，TTL 作用于整个 Hash，不是单个字段
     * 超时时间换算后不足 1ms 时拒绝写入，避免 PEXPIRE 0 删除该键
     *
     * @param key     键
     * @param hashKey 字段名
     * @param list    列表值
     * @param timeout 整个 Hash 键的过期时间
     * @param <T>     元素类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public <T> void hashPutListAndExpire(String key, String hashKey, List<T> list, Duration timeout) {
        long ttlMillis = timeout.toMillis();
        if (ttlMillis <= 0) {
            throw new IllegalArgumentException("Hash 缓存过期时间必须大于零");
        }
        writeJson(list, json -> redisTemplate.execute(RedisScripts.HASH_PUT_AND_EXPIRE, List.of(key),
            String.valueOf(ttlMillis), hashKey, json));
    }

    /**
     * 用一次脚本调用写入多个 Hash 字段并续期整个键，TTL 作用于整个 Hash，不是单个字段
     * 超时时间换算后不足 1ms 时拒绝写入，避免 PEXPIRE 0 删除该键
     *
     * @param key     键
     * @param fields  字段名与值，不能为空
     * @param timeout 整个 Hash 键的过期时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public void hashPutAllAndExpire(String key, Map<String, String> fields, Duration timeout) {
        long ttlMillis = timeout.toMillis();
        if (ttlMillis <= 0) {
            throw new IllegalArgumentException("Hash 缓存过期时间必须大于零");
        }
        if (fields.isEmpty()) {
            throw new IllegalArgumentException("至少需要写入一个 Hash 字段");
        }
        // ARGV 第一个为过期毫秒数，其后按字段名、值成对排列
        Object[] args = Stream.concat(Stream.of(String.valueOf(ttlMillis)),
            fields.entrySet().stream().flatMap(entry -> Stream.of(entry.getKey(), entry.getValue()))).toArray();
        redisTemplate.execute(RedisScripts.HASH_PUT_AND_EXPIRE, List.of(key), args);
    }

    /**
     * 两个 Hash 字段仍存在时才续期整个键，不比较字段内容，也不写回之前读出的旧值
     *
     * @param key         Hash 键
     * @param firstField  必须仍存在的字段
     * @param secondField 必须仍存在的字段
     * @param timeout     整个 Hash 键的过期时间
     * @return {@code boolean} 字段仍在且续期成功时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public boolean hashExpireIfFieldsExist(String key, String firstField, String secondField, Duration timeout) {
        long ttlMillis = timeout.toMillis();
        if (ttlMillis <= 0) {
            throw new IllegalArgumentException("Hash 缓存过期时间必须大于零");
        }
        Long result = redisTemplate.execute(RedisScripts.HASH_EXPIRE_IF_FIELDS_EXIST, List.of(key), firstField,
            secondField, String.valueOf(ttlMillis));
        return Long.valueOf(1L).equals(result);
    }

    /**
     * 两个字段均与期望原值一致时，原子写入新值并续期整个 Hash
     * 期望为空表示字段必须不存在；任一值序列化失败时全部不写入
     *
     * @param key     Hash 键
     * @param first   第一个字段的字段名、原值和新值
     * @param second  第二个字段的字段名、原值和新值
     * @param timeout 整个 Hash 的有效期
     * @return {@code boolean} 比较通过并续期成功时为 true，字段内容与期望不一致时为 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public boolean hashPutPairIfUnchanged(String key, HashFieldUpdate first, HashFieldUpdate second, Duration timeout) {
        // 1. 检查续期时长，避免零或负值导致整个键被删除
        long ttlMillis = timeout.toMillis();
        if (ttlMillis <= 0) {
            throw new IllegalArgumentException("Hash 缓存过期时间必须大于零");
        }

        // 2. 先序列化两个新值，任一失败时不执行写入
        String firstJson = JsonUtils.toJson(first.value());
        String secondJson = JsonUtils.toJson(second.value());
        if (StringUtils.isEmpty(firstJson) || StringUtils.isEmpty(secondJson)) {
            throw new IllegalStateException("Hash 缓存数据序列化失败");
        }

        // 3. 用存在标记区分原字段缺失与空字符串，脚本同时比较两个原值、更新并续期
        Long result = redisTemplate.execute(RedisScripts.HASH_PUT_PAIR_IF_UNCHANGED, List.of(key),
            first.field(), second.field(),
            first.expected() == null ? "0" : "1", StringUtils.defaultString(first.expected()),
            second.expected() == null ? "0" : "1", StringUtils.defaultString(second.expected()),
            firstJson, secondJson, String.valueOf(ttlMillis));
        return Long.valueOf(1L).equals(result);
    }

    /**
     * 读取 Hash 中的列表，保留已缓存的空列表
     * 解析失败也可能得到空列表，不能据此判断缓存内容有效
     *
     * @param key         键
     * @param hashKey     字段名
     * @param elementType 列表元素类型
     * @param <T>         元素泛型
     * @return {@link Optional} 反序列化后的列表；字段缺失时返回 {@link Optional#empty()}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public <T> Optional<List<T>> hashGetListOptional(String key, String hashKey, Class<T> elementType) {
        Object value = hashGet(key, hashKey);
        if (ObjectUtils.isEmpty(value)) {
            return Optional.empty();
        }
        return Optional.of(JsonUtils.fromJsonList(value.toString(), elementType));
    }

    // ==================== Set 操作 ====================

    /**
     * 添加 Set 成员
     *
     * @param key    键
     * @param values 成员值
     * @return {@link Long} 新增数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public Long setAdd(String key, String... values) {
        return redisTemplate.opsForSet().add(key, values);
    }

    /**
     * 获取 Set 全部成员
     *
     * @param key 键
     * @return {@link Set} 成员集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public Set<String> setMembers(String key) {
        return redisTemplate.opsForSet().members(key);
    }

    /**
     * 判断是否为 Set 成员
     *
     * @param key   键
     * @param value 待判断值
     * @return {@link Boolean} 是成员返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public Boolean setIsMember(String key, String value) {
        return redisTemplate.opsForSet().isMember(key, value);
    }

    /**
     * 移除 Set 成员
     *
     * @param key    键
     * @param values 待移除值
     * @return {@link Long} 移除数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public Long setRemove(String key, Object... values) {
        return redisTemplate.opsForSet().remove(key, values);
    }

    // ==================== List 操作 ====================

    /**
     * 从右侧推入 List
     *
     * @param key   键
     * @param value 值
     * @return {@link Long} 列表长度
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public Long listRightPush(String key, String value) {
        return redisTemplate.opsForList().rightPush(key, value);
    }

    /**
     * 获取 List 指定范围的元素
     *
     * @param key   键
     * @param start 起始索引，从 0 开始，负值从末尾计数
     * @param end   结束索引，包含该位置，-1 表示到末尾
     * @return {@link List} 元素列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public List<String> listRange(String key, long start, long end) {
        return redisTemplate.opsForList().range(key, start, end);
    }

    /**
     * 获取 List 长度
     *
     * @param key 键
     * @return {@link Long} 列表长度
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public Long listSize(String key) {
        return redisTemplate.opsForList().size(key);
    }

    // ==================== ZSet 操作 ====================

    /**
     * 原子写入序列化对象到有序集合、裁剪过期分值并续期整个键
     * 超时时间换算后不足 1ms 时拒绝写入，避免 PEXPIRE 0 删除该键
     *
     * @param key              有序集合键
     * @param value            待序列化对象
     * @param score            成员分值
     * @param maxScoreToRemove 分值不高于此值的旧成员会被清理
     * @param timeout          整个有序集合键的有效期
     * @param <T>              对象泛型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public <T> void zsetAddObjectAndTrim(String key, T value, double score, double maxScoreToRemove, Duration timeout) {
        if (timeout == null || timeout.toMillis() <= 0) {
            throw new IllegalArgumentException("有序集合过期时间必须大于零");
        }
        long ttlMillis = timeout.toMillis();
        writeJson(value, json -> redisTemplate.execute(RedisScripts.ZSET_ADD_AND_TRIM_BY_SCORE, List.of(key),
            formatScore(score), json, formatScore(maxScoreToRemove), String.valueOf(ttlMillis)));
    }

    /**
     * 将有序集合分值格式化为 Redis 可解析的字符串，整数分值避免科学计数法
     *
     * @param score 分值
     * @return {@link String} 格式化后的分值文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static String formatScore(double score) {
        if (score == Math.rint(score) && score >= Long.MIN_VALUE && score < (double) Long.MAX_VALUE) {
            return Long.toString((long) score);
        }
        return Double.toString(score);
    }

    /**
     * 按分值区间顺序读取有序集合成员并反序列化为对象列表
     *
     * @param key      有序集合键
     * @param minScore 最小分值（含）
     * @param maxScore 最大分值（含）
     * @param clazz    目标类型
     * @param <T>      对象泛型
     * @return {@link List} 反序列化后的对象列表，键不存在或无匹配成员时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public <T> List<T> zsetRangeObjectsByScore(String key, double minScore, double maxScore, Class<T> clazz) {
        Set<String> rawValues = redisTemplate.opsForZSet().rangeByScore(key, minScore, maxScore);
        if (ObjectUtils.isEmpty(rawValues)) {
            return List.of();
        }
        return rawValues.stream()
            .filter(StringUtils::isNotEmpty)
            .map(json -> JsonUtils.fromJson(json, clazz))
            .filter(Objects::nonNull)
            .toList();
    }

    /**
     * 读取指定分值区间内分值最高的有效对象，区间包含两端
     *
     * @param key      有序集合键
     * @param minScore 最低分值
     * @param maxScore 最高分值
     * @param clazz    对象类型
     * @param <T>      值类型
     * @return {@link Optional} 最高分值的有效对象，区间为空或无有效对象时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public <T> Optional<T> zsetLatestObjectByScore(String key, double minScore, double maxScore, Class<T> clazz) {
        Set<String> latest = redisTemplate.opsForZSet().reverseRangeByScore(key, minScore, maxScore, 0, 1);
        if (ObjectUtils.isEmpty(latest)) {
            return Optional.empty();
        }
        T value = JsonUtils.fromJson(latest.iterator().next(), clazz);
        if (value != null) {
            return Optional.of(value);
        }

        // 最新成员损坏时沿用区间读取，跳过无效成员并取最后一个有效值
        List<T> valid = zsetRangeObjectsByScore(key, minScore, maxScore, clazz);
        return valid.isEmpty() ? Optional.empty() : Optional.of(valid.getLast());
    }

    // ==================== 发布/订阅 ====================

    /**
     * 发布消息到指定频道
     *
     * @param channel 频道名
     * @param message 消息内容
     * @return {@link Long} 发布命令返回的订阅数量，不表示订阅方已经完成业务处理
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public Long publish(String channel, String message) {
        return redisTemplate.convertAndSend(channel, message);
    }

    // ==================== 服务状态 ====================

    /**
     * 读取 Redis 服务的 INFO 信息
     *
     * @return {@link Properties} INFO 各项，连接未返回结果时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public Properties serverInfo() {
        Properties info = redisTemplate.execute((RedisCallback<Properties>) connection -> connection.serverCommands().info());
        return Objects.requireNonNullElseGet(info, Properties::new);
    }

    /**
     * 读取当前库的键数量
     *
     * @return {@code long} 键数量，连接未返回结果时为 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public long databaseSize() {
        Long size = redisTemplate.execute((RedisCallback<Long>) connection -> connection.serverCommands().dbSize());
        return Objects.requireNonNullElse(size, 0L);
    }

    /**
     * 将值序列化为 JSON，非空结果交给 writer，空引用或序列化失败时不写入
     * 不改变已有缓存，过期时间由传入的写入动作处理
     *
     * @param value  待写入的对象或列表
     * @param writer 接受 JSON 文本的写入动作
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    private void writeJson(Object value, Consumer<String> writer) {
        String json = JsonUtils.toJson(value);
        if (StringUtils.isEmpty(json)) {
            return;
        }

        writer.accept(json);
    }

    /**
     * 按原值比较后更新的一个 Hash 字段，由 {@link RedisClient#hashPutPairIfUnchanged} 使用
     *
     * @param field    字段名
     * @param expected 写入前读到的原值，字段不存在时为 null
     * @param value    新值对象，写入时转为 JSON
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public record HashFieldUpdate(String field, String expected, Object value) {
    }
}
