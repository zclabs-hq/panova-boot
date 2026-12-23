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
import java.util.Optional;

/**
 * 扫码登录的一次性 state：生成授权页地址时签发，平台回调后读取并删除
 * <p>
 * state 绑定平台和用途；个人中心绑定还绑定发起的用户和登录会话，换一个会话提交回调不通过
 * 有效期覆盖用户打开手机、扫码和确认的时间，过期后需要刷新二维码
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-29
 */
@Component
public class OAuthStateManager extends AbstractRedisTokenManager {

    /**
     * state 有效期
     */
    public static final Duration TTL = Duration.ofMinutes(5);

    /**
     * 构造扫码 state 管理器
     *
     * @param redisClient Redis 操作工具
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    public OAuthStateManager(RedisClient redisClient) {
        super(redisClient);
    }

    /**
     * 返回扫码 state 的 Redis 类型段
     *
     * @return {@link String} 固定为 {@code oauth-state}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    @Override
    protected String keyType() {
        return "oauth-state";
    }

    /**
     * 签发 state
     *
     * @param loginDevice 登录端协议值
     * @param provider    插件标识
     * @param purpose     用途
     * @param userId      发起绑定的用户 ID，登录时为空
     * @param sessionId   发起绑定的登录会话 ID，登录时为空
     * @return {@link String} state
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    public String issue(String provider, OAuthPurpose purpose, Long userId, Long sessionId, String loginDevice) {
        return issueToken(JsonUtils.toJson(new IssuedState(provider, purpose, userId, sessionId, loginDevice)), TTL);
    }

    /**
     * 读取并删除 state，同一个 state 只能使用一次
     *
     * @param state 平台回调带回的 state
     * @return {@link Optional} 签发时记录的内容；不存在、已使用或已过期时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    public Optional<IssuedState> consume(String state) {
        if (StringUtils.isBlank(state)) {
            return Optional.empty();
        }
        return Optional.ofNullable(JsonUtils.fromJson(readAndDeleteValue(state), IssuedState.class));
    }

    /**
     * 签发 state 时记录的内容
     *
     * @param loginDevice 登录端协议值
     * @param provider    插件标识
     * @param purpose     用途
     * @param userId      发起绑定的用户 ID，登录时为空
     * @param sessionId   发起绑定的登录会话 ID，登录时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    public record IssuedState(String provider, OAuthPurpose purpose, Long userId, Long sessionId, String loginDevice) {
    }
}
