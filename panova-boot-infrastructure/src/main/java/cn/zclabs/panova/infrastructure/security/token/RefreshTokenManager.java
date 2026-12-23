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

package cn.zclabs.panova.infrastructure.security.token;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.sensitive.SensitiveType;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * 使用 Redis 签发、读取和撤销刷新令牌，存储结构为
 * {@code panova:auth:refresh-token:{tokenValue} → userId:tenantId:deviceType}
 * 用户状态、租户资格和令牌轮换策略由业务层校验；读取有效记录不会使令牌失效或延长其有效期
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-22
 */
@Slf4j
@Component
public class RefreshTokenManager extends AbstractRedisTokenManager {

    /**
     * 构造刷新令牌管理器
     *
     * @param redisClient Redis 操作工具；刷新令牌有效期由签发调用方传入
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public RefreshTokenManager(RedisClient redisClient) {
        super(redisClient);
    }

    /**
     * 返回刷新令牌的 Redis 类型段
     *
     * @return {@link String} 固定为 {@code refresh-token}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @Override
    protected String keyType() {
        return "refresh-token";
    }

    /**
     * 刷新令牌绑定记录
     *
     * @param userId     登录用户 ID
     * @param tenantId   当前租户 ID；平台身份为 {@code null}
     * @param deviceType 登录端类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public record RefreshRecord(Long userId, Long tenantId, String deviceType) {

        /**
         * 判断刷新令牌是否绑定平台身份；平台身份不携带租户 ID
         *
         * @return {@code boolean} true 表示平台身份
         * @author payne.zhuang
         * @since 1.0.0 - 2026-03-22
         */
        public boolean isPlatform() {
            return tenantId == null;
        }
    }

    /**
     * 按调用方指定有效期签发刷新令牌，值格式为 {@code userId:tenantId:deviceType}，平台 tenantId 为空
     * 刷新时须沿用原租户和登录端，不能据此切换身份
     *
     * @param userId     登录用户 ID
     * @param tenantId   当前租户 ID；平台身份传 {@code null}
     * @param deviceType 登录端类型
     * @param ttl        本次刷新令牌有效期
     * @return {@link String} 刷新令牌值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public String issue(Long userId, Long tenantId, String deviceType, Duration ttl) {
        String value = "%d:%s:%s".formatted(userId, tenantId == null ? Chars.EMPTY : tenantId.toString(), StringUtils.defaultString(deviceType));
        String refreshToken = issueToken(value, ttl);
        log.debug("签发刷新令牌, userId={}, tenantId={}, deviceType={}, ttlSeconds={}, token={}",
            userId, tenantId, deviceType, ttl.toSeconds(), SensitiveType.maskToken(refreshToken));
        return refreshToken;
    }

    /**
     * 读取并解析刷新令牌的 Redis 记录，不删除令牌记录，也不校验用户、租户的当前状态
     * 空白令牌、记录缺失或记录格式不符时返回空；格式不符的记录会被删除
     *
     * @param refreshToken 刷新令牌值
     * @return {@link Optional} 可解析的绑定记录；记录缺失或格式不符时为空，Redis 异常向上传播
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public Optional<RefreshRecord> validate(String refreshToken) {
        if (StringUtils.isBlank(refreshToken)) {
            return Optional.empty();
        }

        // 1. 读取刷新令牌绑定值
        String value = readValue(refreshToken);
        if (value == null) {
            log.debug("刷新令牌无效或已过期, token={}", SensitiveType.maskToken(refreshToken));
            return Optional.empty();
        }

        // 2. 解析 userId:tenantId:deviceType
        try {
            return Optional.of(parse(value));
        } catch (IllegalArgumentException ex) {
            // 3. 值格式非法视为异常数据，删除后视为校验失败
            deleteToken(refreshToken);
            log.warn("刷新令牌数据格式异常，已清理记录: token={}", SensitiveType.maskToken(refreshToken), ex);
            return Optional.empty();
        }
    }

    /**
     * 解析刷新令牌缓存值为 {@link RefreshRecord}
     *
     * @param value 缓存值，格式 {@code userId:tenantId:deviceType}，平台身份的 tenantId 为空
     * @return {@link RefreshRecord} 刷新令牌记录
     * @throws IllegalArgumentException 不是三段、登录端类型为空或用户、租户 ID 非法时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private RefreshRecord parse(String value) {
        String[] parts = value.split(Chars.COLON, -1);
        if (parts.length != 3 || StringUtils.isBlank(parts[2])) {
            throw new IllegalArgumentException("刷新令牌记录不是 userId:tenantId:deviceType 格式");
        }
        Long tenantId = parts[1].isBlank() ? null : Long.valueOf(parts[1]);
        return new RefreshRecord(Long.valueOf(parts[0]), tenantId, parts[2]);
    }

    /**
     * 删除刷新令牌，使其不能再次使用
     *
     * @param refreshToken 刷新令牌值；空白时不执行删除
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public void revoke(String refreshToken) {
        if (StringUtils.isBlank(refreshToken)) {
            return;
        }
        deleteToken(refreshToken);
        log.debug("吊销刷新令牌, token={}", SensitiveType.maskToken(refreshToken));
    }

    /**
     * 吊销扫描时查到的指定用户的刷新令牌，供修改或重置密码等低频操作使用
     * 刷新令牌键没有按用户索引，需按键前缀扫描，扫描和删除分开执行
     * 续期时还须校验令牌对应的登录会话处于 {@code ACTIVE} 状态
     *
     * @param userId 用户 ID，为空时返回 0
     * @return {@code int} 实际删除的刷新令牌数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public int revokeAllByUserId(Long userId) {
        if (userId == null) {
            return 0;
        }

        // 1. 扫描刷新令牌键，按值中的用户 ID 和分隔符核对归属
        String valuePrefix = userId + Chars.COLON;
        List<String> matchedKeys = redisClient.scanKeys(buildKey("*")).stream()
            .filter(key -> {
                String value = redisClient.get(key);
                return value != null && value.startsWith(valuePrefix);
            })
            .toList();

        // 2. 批量删除匹配的键，以 Redis 返回的实际删除数为准
        if (matchedKeys.isEmpty()) {
            return 0;
        }
        int removed = Math.toIntExact(redisClient.delete(matchedKeys));
        log.info("已按用户删除全部刷新令牌, userId={}, 数量={}", userId, removed);
        return removed;
    }
}
