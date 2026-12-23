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

/**
 * 声明式防重提交的键计算模式
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
public enum IdempotentMode {

    /**
     * 优先使用请求头 {@code X-Idempotency-Key} 计算防重摘要，未携带请求头时回退至方法参数摘要
     */
    TOKEN,

    /**
     * 按方法签名与可序列化参数计算 SHA-256 摘要，阻止相同参数在防重窗口内重复提交
     */
    PARAM_HASH
}
