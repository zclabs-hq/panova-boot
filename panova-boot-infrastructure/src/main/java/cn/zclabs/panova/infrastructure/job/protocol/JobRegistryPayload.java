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

package cn.zclabs.panova.infrastructure.job.protocol;

/**
 * 执行器向调度中心注册或注销节点时提交的请求载荷
 *
 * @param registryGroup 注册分组类型，固定为 EXECUTOR
 * @param registryKey   执行器应用标识 AppName
 * @param registryValue 当前执行器可访问地址
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
public record JobRegistryPayload(String registryGroup, String registryKey, String registryValue) {
}
