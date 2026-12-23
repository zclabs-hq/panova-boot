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

package cn.zclabs.panova.infrastructure.datascope;

import java.lang.annotation.*;

/**
 * 通过 Spring 代理临时关闭当前线程的数据范围，结束后恢复，租户隔离仍生效
 * 标注处须说明授权依据；非代理调用使用 {@code DataScopeContextHolder.callUnscoped}，异步任务须自行传递上下文
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Documented
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface DataScopeUnscoped {
}
