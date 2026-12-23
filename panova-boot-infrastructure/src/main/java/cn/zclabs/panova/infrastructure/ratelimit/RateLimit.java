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

package cn.zclabs.panova.infrastructure.ratelimit;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.enums.ResultCode;

import java.lang.annotation.*;
import java.util.concurrent.TimeUnit;

/**
 * 方法限流注解，窗口从 Redis 计数键首次创建时开始，后续请求不续期
 * 主键和第二个键都未超限时才统一增加计数
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-24
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RateLimit {

    /**
     * 主限流键的 SpEL 表达式，结果摘要后作为计数键；空字符串时使用类名和方法名
     *
     * @return {@link String} 限流键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    String key() default Chars.EMPTY;

    /**
     * 第二个限流键，适合同时限制账号和来源地址
     *
     * @return {@link String} 第二个限流键；留空时不使用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    String secondaryKey() default Chars.EMPTY;

    /**
     * 第二个限流键的窗口上限
     *
     * @return {@code int} 最大请求数；小于等于 0 时沿用 {@link #max()}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    int secondaryMax() default 0;

    /**
     * 时间窗口内最大请求数
     *
     * @return {@code int} 最大请求数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    int max() default 100;

    /**
     * 时间窗口数值，与 {@link #timeUnit()} 一起决定计数键的过期时间
     *
     * @return {@code long} 窗口大小，默认 1
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    long window() default 1;

    /**
     * 时间窗口单位，用于把 {@link #window()} 换算成 Redis 过期秒数
     *
     * @return {@link TimeUnit} 窗口单位，默认分钟
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    TimeUnit timeUnit() default TimeUnit.MINUTES;

    /**
     * 限流触发后的提示消息
     *
     * @return {@link String} 提示消息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    String message() default "common.rate-limit.exceeded";

    /**
     * 触发限流时返回的业务码
     *
     * @return {@link ResultCode} 响应业务码，默认沿用参数错误
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    ResultCode resultCode() default ResultCode.BAD_REQUEST;
}
