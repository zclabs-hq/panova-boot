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

import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

/**
 * 扫码账号的待绑定令牌：扫码的平台账号还没有绑定时签发，保存平台账号，用户登录已有账号时携带，登录成功后完成绑定
 * <p>
 * 登录前只核对令牌是否有效，凭据通过后才读取并删除，密码输错时可以继续使用同一个令牌
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-29
 */
@Component
public class OAuthBindTokenManager extends AbstractRedisTokenManager {

    /**
     * 令牌有效期
     */
    public static final Duration TTL = Duration.ofMinutes(5);

    /**
     * 构造待绑定令牌管理器
     *
     * @param redisClient Redis 操作工具
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    public OAuthBindTokenManager(RedisClient redisClient) {
        super(redisClient);
    }

    /**
     * 返回待绑定令牌的 Redis 类型段
     *
     * @return {@link String} 固定为 {@code oauth-bind}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    @Override
    protected String keyType() {
        return "oauth-bind";
    }

    /**
     * 为未绑定的平台账号签发令牌
     *
     * @param binding 待绑定的平台账号
     * @return {@link String} 待绑定令牌
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    public String issue(PendingBinding binding) {
        return issueToken(JsonUtils.toJson(binding), TTL);
    }

    /**
     * 核对令牌是否仍有效，不删除令牌
     *
     * @param bindToken 待绑定令牌
     * @return {@code boolean} 令牌存在时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    public boolean exists(String bindToken) {
        return StringUtils.isNotBlank(bindToken) && readValue(bindToken) != null;
    }

    /**
     * 读取并删除令牌，同一个令牌只能完成一次绑定
     *
     * @param bindToken 待绑定令牌
     * @return {@link Optional} 待绑定的平台账号；不存在、已使用或已过期时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    public Optional<PendingBinding> consume(String bindToken) {
        if (StringUtils.isBlank(bindToken)) {
            return Optional.empty();
        }
        return Optional.ofNullable(JsonUtils.fromJson(readAndDeleteValue(bindToken), PendingBinding.class));
    }

    /**
     * 待绑定的平台账号
     *
     * @param provider    插件标识
     * @param subject     平台账号标识
     * @param displayName 平台账号昵称，可为空
     * @param extra       平台附加标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    public record PendingBinding(String provider, String subject, String displayName, Map<String, String> extra) {
    }
}
