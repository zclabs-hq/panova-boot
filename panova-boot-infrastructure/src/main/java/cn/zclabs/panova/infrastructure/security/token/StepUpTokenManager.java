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

import cn.zclabs.panova.infrastructure.cache.RedisClient;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Objects;

/**
 * 身份验证令牌：用户输入密码或验证码验证身份后签发，绑定用户和登录会话
 * <p>
 * 绑定会话主键而不是访问令牌，访问令牌刷新后仍然有效；有效期内可以连续完成多项操作，不在使用后删除，
 * 换一个登录会话或换一个用户提交都不通过
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-22
 */
@Component
public class StepUpTokenManager extends AbstractRedisTokenManager {

    /**
     * 令牌有效期
     */
    public static final Duration TTL = Duration.ofMinutes(10);

    /**
     * 绑定值模板：{@code {用户 ID}:{登录会话 ID}}
     */
    private static final String VALUE_TEMPLATE = "%d:%d";

    /**
     * 构造身份验证令牌管理器
     *
     * @param redisClient Redis 操作工具
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public StepUpTokenManager(RedisClient redisClient) {
        super(redisClient);
    }

    /**
     * 返回身份验证令牌的 Redis 类型段
     *
     * @return {@link String} 固定为 {@code step-up}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @Override
    protected String keyType() {
        return "step-up";
    }

    /**
     * 为已验证身份的用户签发令牌
     *
     * @param userId    用户 ID
     * @param sessionId 当前登录会话 ID
     * @return {@link String} 身份验证令牌
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public String issue(Long userId, Long sessionId) {
        return issueToken(VALUE_TEMPLATE.formatted(userId, sessionId), TTL);
    }

    /**
     * 核对令牌是否仍有效且属于该用户和登录会话；核对不删除令牌
     *
     * @param stepUpToken 身份验证令牌
     * @param userId      当前用户 ID
     * @param sessionId   当前登录会话 ID
     * @return {@code boolean} 令牌存在且绑定的是该用户和会话时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public boolean matches(String stepUpToken, Long userId, Long sessionId) {
        if (StringUtils.isBlank(stepUpToken) || userId == null || sessionId == null) {
            return false;
        }
        return Objects.equals(readValue(stepUpToken), VALUE_TEMPLATE.formatted(userId, sessionId));
    }
}
