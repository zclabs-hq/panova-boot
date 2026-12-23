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

package cn.zclabs.panova.infrastructure.datascope.registry;

/**
 * 外部数据资源的显式授权筛选字段定义，用于在没有本地 DO/TableInfo 元数据时提供白名单列与标量类型
 *
 * @param property 前端与规则树使用的字段属性名
 * @param column   远端或目标表中的物理列名
 * @param type     字段对应的 Java 标量类型
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
public record DataResourceFilterField(String property, String column, Class<?> type) {
}
