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

package cn.zclabs.panova.infrastructure.log.capture;

import java.lang.annotation.*;

/**
 * 声明入站接口日志的记录方式，方法注解优先于类注解，未声明时完整记录
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
@Documented
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface ApiLog {

    /**
     * 记录方式
     *
     * @return {@link ApiLogMode} 记录方式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    ApiLogMode value();
}
