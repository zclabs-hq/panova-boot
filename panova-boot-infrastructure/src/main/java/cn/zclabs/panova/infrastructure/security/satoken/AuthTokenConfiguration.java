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

package cn.zclabs.panova.infrastructure.security.satoken;

import cn.dev33.satoken.stp.StpLogic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 注册 JWT Simple 登录逻辑，并在单次请求中复用已查到的正常用户 ID
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
@Configuration
public class AuthTokenConfiguration {

    /**
     * 使用 JWT Simple 原实现生成令牌，只为重复读取同一令牌用户 ID 的请求减少 DAO 查询
     * 登录状态、设备、活跃时间和权限仍交给 Sa-Token 原流程处理
     *
     * @return {@link StpLogic} 同一请求可复用正常用户 ID 的 JWT Simple 逻辑
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @Bean
    public StpLogic stpLogic() {
        return new RequestScopedJwtStpLogic();
    }
}
