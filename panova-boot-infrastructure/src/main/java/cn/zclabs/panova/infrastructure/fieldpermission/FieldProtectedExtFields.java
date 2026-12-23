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

package cn.zclabs.panova.infrastructure.fieldpermission;

import java.lang.annotation.*;

/**
 * 声明承载租户自定义扩展字段映射的响应属性，标注在 {@link FieldPermissionResource} 类的 {@code Map} 字段上
 * <p>
 * 序列化时只写出当前用户可见的键，不复制或修改原映射
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
@Documented
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface FieldProtectedExtFields {
}
