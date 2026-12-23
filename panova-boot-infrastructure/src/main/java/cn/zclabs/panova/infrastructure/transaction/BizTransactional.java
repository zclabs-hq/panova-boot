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

package cn.zclabs.panova.infrastructure.transaction;

import org.springframework.transaction.annotation.Transactional;

import java.lang.annotation.*;

/**
 * 为业务方法声明遇到 Exception 时回滚的事务，包含受检异常
 * <p>
 * 传播方式、隔离级别、超时和只读设置沿用 Transactional 默认值，本注解不提供这些配置项
 * 需要自定义事务属性时直接使用 Transactional，调用仍须经过 Spring 事务代理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-24
 */

@Inherited
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
@Transactional(rollbackFor = Exception.class)
public @interface BizTransactional {
}
