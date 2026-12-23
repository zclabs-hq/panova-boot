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
 * 声明受字段级权限管控的单个属性，标注在 {@link FieldPermissionResource} 类的字段上
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Documented
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface FieldProtected {

    /**
     * 字段展示名称的国际化键
     *
     * @return {@link String} 国际化消息键
     */
    String labelKey();

    /**
     * 字段本身是否支持编辑；为 {@code false} 表示只读展示字段，角色面板仅开放只读与隐藏两档
     *
     * @return {@code boolean} 默认为 {@code true}
     */
    boolean editable() default true;

    /**
     * 字段在新增时是否必填；为 {@code true} 且当前用户无编辑权限时，禁止新增和导入
     *
     * @return {@code boolean} 默认为 {@code false}
     */
    boolean required() default false;
}
