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

package cn.zclabs.panova.infrastructure.idempotent;

import java.lang.annotation.*;

/**
 * 声明式接口防重提交注解，基于 Redis 原子占位与原子释放脚本拦截重复点击与网络重放
 * <p>
 * 正常执行完成后保留防重标记直至过期，方法抛出异常时按 {@link #unlockOnException()} 决定是否立即释放以允许重试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Idempotent {

    /**
     * 可选的业务分段前缀（如 {@code sls:order:submit}），拼接在固定根前缀 {@code panova:idempotent:} 之后；
     * 留空时省略该分段，最终键为 {@code panova:idempotent:{prefix?}:{userIdOrAnon}:{keyDigest}}
     *
     * @return {@link String} 业务分段前缀，默认空串
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    String prefix() default "";

    /**
     * 防重窗口秒数，至少为 1 秒
     *
     * @return {@code long} 过期秒数，默认 5 秒
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    long timeoutSeconds() default 5L;

    /**
     * 防重键计算模式
     *
     * @return {@link IdempotentMode} 防重模式，默认参数摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    IdempotentMode mode() default IdempotentMode.PARAM_HASH;

    /**
     * 目标方法抛出异常时是否按请求标识原子释放防重键，便于客户端修正后立即重试
     *
     * @return {@code boolean} 默认 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    boolean unlockOnException() default true;

    /**
     * 触发防重拦截时的国际化消息键
     *
     * @return {@link String} 消息键，默认 {@code common.repeat-submit}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    String message() default "common.repeat-submit";
}
